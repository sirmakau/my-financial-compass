import { useEffect, useMemo, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { api, API_BASE_URL } from "@/lib/api";
import { useAccounts, useCategories, useCreateTransactionsBatch } from "@/hooks/useFinance";
import { useAuth } from "@/hooks/useAuth";
import { formatKES, isoToLocalInputValue } from "@/lib/format";
import { extractFulizaBatch, impliedOutstanding, reconcileFuliza, FULIZA_TOLERANCE } from "@/lib/fuliza";
import { isFuliza } from "@/lib/finance";

import { Card } from "@/components/ui/card";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { Label } from "@/components/ui/label";
import { Input } from "@/components/ui/input";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { Badge } from "@/components/ui/badge";
import { TrendingUp, Loader2, AlertCircle, Check, X, AlertTriangle, Inbox as InboxIcon, KeyRound, Copy, Trash2, Plus, ChevronDown } from "lucide-react";
import { toast } from "sonner";

const ENDPOINT = `${API_BASE_URL}/sms-inbox/webhook`;


interface ParsedTxn {
  mpesa_ref: string | null;
  type: string;
  subtype?: "expense" | "income" | "transfer" | "loan" | "receivable" | "repayment";
  amount: number;
  counterparty: string | null;
  purpose?: string | null;
  occurred_at: string;
  description: string;
  suggested_category: string;
  raw_message: string;
  confidence: number;
  target?: "mpesa" | "fuliza" | "kcb" | "ziidi" | "cash" | "other";
  source_account_hint?: string | null;
  dest_account_hint?: string | null;
  fuliza_outstanding?: number | null;
  pending?: boolean;
  notes?: string;
}

interface Row extends ParsedTxn {
  _id: string;
  category_id: string | null;
  account_id_override: string | null; // user can override the routed account
  include: boolean;
}

const SAMPLE = `QGH7X8K9LM Confirmed. Ksh1,250.00 sent to JOHN DOE 0712345678 on 2/5/26 at 10:32 AM. New M-PESA balance is Ksh4,820.00. Transaction cost, Ksh22.00.

QGH7Y2P3QR Confirmed. You have received Ksh5,000.00 from JANE SMITH 0723456789 on 2/5/26 at 2:14 PM. New M-PESA balance is Ksh9,820.00.`;

const ImportSMS = () => {
  const { user } = useAuth();
  const { data: accounts = [] } = useAccounts();
  const { data: cats = [] } = useCategories();
  const batch = useCreateTransactionsBatch();
  const qc = useQueryClient();

  // ---- Phone inbox (same page) ----
  const inbox = useQuery({
    queryKey: ["sms_inbox"],
    queryFn: async () => {
      const data = await api<{ items: { id: string; body: string; sender: string | null }[] }>("/sms-inbox");
      return data.items;
    },
    refetchInterval: 30000,
  });

  const key = useQuery({
    queryKey: ["sms_key", user?.id],
    enabled: !!user,
    queryFn: async () => {
      const data = await api<{ token: string | null }>("/sms-inbox/key");
      return data.token;
    },
  });
  const [phoneOpen, setPhoneOpen] = useState(false);
  const [selected, setSelected] = useState<string[]>([]);
  const toggleSel = (id: string) => setSelected((s) => (s.includes(id) ? s.filter((x) => x !== id) : [...s, id]));
  const addSelected = () => {
    const items = (inbox.data ?? []).filter((m) => selected.includes(m.id));
    items.forEach((m) => loadMessage(m));
    if (items.length) toast.info(`${items.length} message${items.length > 1 ? "s" : ""} added — tap Parse with AI.`);
    setSelected([]);
  };
  const dismissSelected = async () => {
    for (const id of selected) await dismissMessage(id);
    setSelected([]);
  };

  const genKey = async () => {
    if (!user) return;
    try {
      await api("/sms-inbox/key", { method: "POST" });
      toast.success(key.data ? "Key replaced — update your phone" : "Key created");
      qc.invalidateQueries({ queryKey: ["sms_key"] });
    } catch {
      toast.error("Could not create key");
    }
  };

  const dismissMessage = async (id: string) => {
    await api(`/sms-inbox/${id}/dismiss`, { method: "POST" });
    setInboxIds((ids) => ids.filter((i) => i !== id));
    qc.invalidateQueries({ queryKey: ["sms_inbox"] });
    qc.invalidateQueries({ queryKey: ["sms_inbox_count"] });
  };

  const loadMessage = (m: { id: string; body: string }) => {
    setText((t) => (t.trim() ? `${t.trim()}\n\n${m.body}` : m.body));
    setInboxIds((ids) => (ids.includes(m.id) ? ids : [...ids, m.id]));
  };

  const loadAll = () => {
    const items = inbox.data ?? [];
    if (items.length === 0) return;
    setText((t) => {
      const existing = t.trim();
      const bodies = items.map((i) => i.body);
      return existing ? `${existing}\n\n${bodies.join("\n\n")}` : bodies.join("\n\n");
    });
    setInboxIds((ids) => Array.from(new Set([...ids, ...items.map((i) => i.id)])));
    toast.info(`${items.length} message${items.length > 1 ? "s" : ""} added — tap Parse with AI to review.`);
  };

  const [text, setText] = useState("");
  const [inboxIds, setInboxIds] = useState<string[]>([]);
  useEffect(() => {
    const ids = new URLSearchParams(window.location.search).get("inbox");
    if (!ids) return;
    const list = ids.split(",").filter(Boolean);
    api<{ items: { id: string; body: string }[] }>("/sms-inbox").then(({ items }) => {
      const data = items.filter((item) => list.includes(item.id));
      if (data.length) {
        setText(data.map((d) => d.body).join("\n\n"));
        setInboxIds(data.map((d) => d.id));
        toast.info(`Loaded ${data.length} SMS from inbox — tap Parse to review.`);
      }
    });
  }, []);
  const [accountId, setAccountId] = useState<string>("");
  const [parsing, setParsing] = useState(false);
  const [rows, setRows] = useState<Row[]>([]);
  const [warnings, setWarnings] = useState<string[]>([]);
  const [errors, setErrors] = useState<string[]>([]);

  const mpesaAccounts = useMemo(() => accounts.filter((a) => a.type === "cash"), [accounts]);
  const fulizaAccount = useMemo(
    () => accounts.find((a) => a.type === "debt" && isFuliza(a)),
    [accounts],
  );

  // Map a target/hint label → an existing account id (case-insensitive name match)
  const resolveAccountId = (label?: string | null): string | null => {
    if (!label) return null;
    const norm = label.toLowerCase().replace(/[-\s]/g, "");
    // Heuristics: try exact-ish name, then aliases
    const direct = accounts.find((a) => a.name.toLowerCase().replace(/[-\s]/g, "") === norm);
    if (direct) return direct.id;
    if (/mpesa/.test(norm)) return accounts.find((a) => /m-?pesa/i.test(a.name))?.id ?? null;
    if (/kcb/.test(norm)) return accounts.find((a) => /kcb/i.test(a.name))?.id ?? null;
    if (/ziidi/.test(norm)) return accounts.find((a) => /ziidi/i.test(a.name))?.id ?? null;
    if (/fuliza/.test(norm)) return fulizaAccount?.id ?? null;
    if (/cash/.test(norm)) return accounts.find((a) => /cash/i.test(a.name))?.id ?? null;
    return null;
  };

  const findCategoryIdByName = (name: string): string | null => {
    const exact = cats.find((c) => c.name.toLowerCase() === name.toLowerCase());
    return exact?.id ?? cats.find((c) => c.name === "Miscellaneous")?.id ?? cats.find((c) => c.name === "Other")?.id ?? null;
  };

  const parse = async () => {
    if (!text.trim()) return toast.error("Paste M-Pesa messages first");
    if (!accountId) return toast.error("Select the default M-Pesa account to import into");
    setParsing(true);
    try {
      interface ApiParsed {
        mpesaRef: string | null;
        type: string;
        subtype?: ParsedTxn["subtype"];
        amount: number;
        counterparty: string | null;
        occurredAt: string;
        description: string;
        suggestedCategory: string;
        rawMessage: string;
        confidence: number;
        target?: ParsedTxn["target"];
        sourceAccountHint?: string | null;
      }

      const data = await api<{ transactions: ApiParsed[]; warnings?: string[]; errors?: string[] }>(
        "/mpesa/parse",
        { method: "POST", body: { messages: text, categories: cats.map((c) => c.name) } },
      );
      const parsed: ParsedTxn[] = (data?.transactions ?? []).map((p) => ({
        mpesa_ref: p.mpesaRef,
        type: p.type,
        subtype: p.subtype,
        amount: p.amount,
        counterparty: p.counterparty,
        occurred_at: p.occurredAt,
        description: p.description,
        suggested_category: p.suggestedCategory,
        raw_message: p.rawMessage,
        confidence: p.confidence,
        target: p.target,
        source_account_hint: p.sourceAccountHint ?? null,
      }));
      setWarnings(Array.isArray(data?.warnings) ? data.warnings : []);
      setErrors(Array.isArray(data?.errors) ? data.errors : []);
      if (parsed.length === 0) {
        toast.warning("No valid transactions parsed");
        setRows([]);
        return;
      }
      setRows(parsed.map((p, i) => {
        // Resolve account from target / source_account_hint (for outflow leg)
        const routed =
          resolveAccountId(p.target === "fuliza" ? "fuliza" : p.target) ??
          resolveAccountId(p.source_account_hint) ??
          (p.subtype === "transfer" && p.amount > 0 ? resolveAccountId(p.dest_account_hint) : null);
        return {
          ...p,
          _id: `${i}-${p.mpesa_ref ?? Math.random()}`,
          category_id: findCategoryIdByName(p.suggested_category),
          account_id_override: routed,
          include: true,
        };
      }));
      setFulizaAck(false);
      toast.success(`Parsed ${parsed.length} transaction${parsed.length > 1 ? "s" : ""}. Review below.`);
    } catch (e) {
      toast.error((e as Error).message);
    } finally {
      setParsing(false);
    }
  };

  const confirmAll = async () => {
    let selected = rows.filter((r) => r.include);
    if (selected.length === 0) return toast.error("Nothing selected");
    if (fulizaCheck?.mismatch && !fulizaAck) {
      return toast.error("Fuliza outstanding mismatch — review and acknowledge before saving.");
    }

    // Pre-check duplicates by mpesa_ref to keep imports idempotent across pages.
    const refs = selected.map((r) => r.mpesa_ref).filter((x): x is string => !!x);
    if (refs.length > 0) {
      const existing = await api<{ transactions: { mpesaRef: string | null }[] }>(
        "/transactions?limit=1000&offset=0&direction=all",
      );
      const dupSet = new Set(existing.transactions.map((e) => e.mpesaRef).filter(Boolean));
      const skipped = selected.filter((r) => r.mpesa_ref && dupSet.has(r.mpesa_ref));
      if (skipped.length > 0) {
        selected = selected.filter((r) => !r.mpesa_ref || !dupSet.has(r.mpesa_ref));
        toast.warning(`Skipped ${skipped.length} duplicate${skipped.length > 1 ? "s" : ""} already imported.`);
        setRows((rs) => rs.map((r) => (r.mpesa_ref && dupSet.has(r.mpesa_ref) ? { ...r, include: false } : r)));
      }
      if (selected.length === 0) return;
    }

    try {
      await batch.mutateAsync(selected.map((r) => {
        const useFuliza = r.target === "fuliza" && fulizaAccount;
        const account_id = useFuliza ? fulizaAccount!.id : (r.account_id_override ?? accountId);
        return {
          account_id,
          category_id: r.category_id,
          amount: r.pending ? 0 : r.amount, // pending rows don't move balance; original amount stored in metadata
          occurred_at: r.occurred_at,
          description: r.description + (r.purpose ? ` · ${r.purpose}` : ""),
          counterparty: r.counterparty,
          mpesa_ref: r.mpesa_ref,
          raw_message: r.raw_message,
          status: r.pending ? "pending" : "completed",
          metadata: {
            subtype: r.subtype ?? null,
            purpose: r.purpose ?? null,
            target: r.target ?? null,
            source_account_hint: r.source_account_hint ?? null,
            dest_account_hint: r.dest_account_hint ?? null,
            pending_amount: r.pending ? r.amount : undefined,
          },
        } as any;
      }));
      toast.success(`Imported ${selected.length} transaction${selected.length > 1 ? "s" : ""}`);
      if (inboxIds.length) {
        for (const id of inboxIds) {
          await api(`/sms-inbox/${id}/approve`, { method: "POST" }).catch(() => undefined);
        }
        setInboxIds([]);
        qc.invalidateQueries({ queryKey: ["sms_inbox"] });
        qc.invalidateQueries({ queryKey: ["sms_inbox_count"] });
      }
      setRows([]); setText("");
    } catch (e) {
      const msg = (e as Error).message;
      if (msg.includes("duplicate") || msg.includes("uniq_mpesa_ref")) {
        toast.error("Some transactions already exist (duplicate M-Pesa ref). Remove them and retry.");
      } else {
        toast.error(msg);
      }
    }
  };

  const update = (id: string, patch: Partial<Row>) =>
    setRows((rs) => rs.map((r) => (r._id === id ? { ...r, ...patch } : r)));

  // Reconcile SMS-reported "Total Fuliza outstanding" vs our computed debt.
  // Runs on every import: the reported figure comes from the parsed rows when available,
  // otherwise it is read straight out of the pasted SMS text (explicit total, or limit − available).
  const fulizaCheck = useMemo(() => {
    const fulizaRows = rows.filter((r) => r.include && r.target === "fuliza");

    // Preferred source: the AI-extracted outstanding on the latest fuliza row.
    const reportedRows = fulizaRows.filter(
      (r) => typeof r.fuliza_outstanding === "number" && r.fuliza_outstanding !== null,
    );
    const latest = [...reportedRows].sort((a, b) => a.occurred_at.localeCompare(b.occurred_at)).pop();

    let reported: number | null = latest ? Number(latest.fuliza_outstanding) : null;
    let applied: number[] = latest
      ? fulizaRows.filter((r) => r.occurred_at <= latest.occurred_at).map((r) => Number(r.amount))
      : [];

    // Fallback: read the outstanding directly from the raw pasted SMS.
    if (reported === null) {
      const facts = extractFulizaBatch(text);
      const withTotal = [...facts].reverse().find((f) => impliedOutstanding(f) !== null);
      if (!withTotal) return null;
      reported = impliedOutstanding(withTotal)!;
      applied = fulizaRows.map((r) => Number(r.amount));
    }

    return reconcileFuliza({
      fulizaBalance: fulizaAccount ? Number(fulizaAccount.balance ?? 0) : null,
      appliedAmounts: applied,
      reportedOutstanding: reported,
      tolerance: FULIZA_TOLERANCE,
    });
  }, [rows, fulizaAccount, text]);


  const [fulizaAck, setFulizaAck] = useState(false);


  return (
    <div className="space-y-6">
      <header>
        <h1 className="font-display text-2xl font-semibold tracking-tight md:text-3xl">Messages &amp; Import</h1>
        <p className="text-sm text-muted-foreground">
          Messages forwarded from your phone land below — add them to the importer, let AI extract the details, then review and confirm before saving.
        </p>
      </header>

      <Card className="border-border/60 p-4 space-y-3">
        <div className="flex items-center justify-between gap-2">
          <h2 className="flex items-center gap-2 font-semibold"><InboxIcon className="h-4 w-4" />From your phone ({(inbox.data ?? []).length})</h2>
          {(inbox.data ?? []).length > 0 && (
            <div className="flex flex-wrap items-center gap-2">
              <label className="flex items-center gap-1 text-xs">
                <input
                  type="checkbox"
                  checked={selected.length === (inbox.data ?? []).length}
                  onChange={(e) => setSelected(e.target.checked ? (inbox.data ?? []).map((m) => m.id) : [])}
                />
                Select all
              </label>
              {selected.length > 0 && (
                <>
                  <Button size="sm" variant="outline" onClick={addSelected}>Add selected ({selected.length})</Button>
                  <Button size="sm" variant="ghost" onClick={dismissSelected}>Dismiss ({selected.length})</Button>
                </>
              )}
              <Button size="sm" onClick={loadAll}><Plus className="mr-1 h-4 w-4" />Add all</Button>
            </div>
          )}
        </div>
        {inbox.isLoading ? <p className="text-sm text-muted-foreground">Loading…</p>
          : inbox.error ? <div className="text-sm text-destructive">Couldn't load inbox. <Button variant="link" size="sm" onClick={() => inbox.refetch()}>Retry</Button></div>
          : (inbox.data ?? []).length === 0 ? (
            <div className="flex flex-col items-center gap-2 py-6 text-center text-sm text-muted-foreground">
              <InboxIcon className="h-8 w-8" />
              No new messages. Once your phone is set up below, new M-Pesa SMS will show up here within seconds — or paste messages manually.
            </div>
          ) : (
            <ul className="divide-y divide-border/60">
              {(inbox.data ?? []).map((m: any) => (
                <li key={m.id} className="flex items-start gap-3 py-3">
                  <input type="checkbox" className="mt-1" aria-label="Select message" checked={selected.includes(m.id)} onChange={() => toggleSel(m.id)} />
                  <div className="flex-1 min-w-0">
                    <p className="text-xs text-muted-foreground">{new Date(m.received_at).toLocaleString("en-KE")}{m.sender ? ` · ${m.sender}` : ""}</p>
                    <p className="font-mono-figure break-words text-sm">{m.body}</p>
                  </div>
                  <div className="flex shrink-0 items-center gap-1">
                    <Button size="sm" variant="outline" onClick={() => loadMessage(m)}>Add</Button>
                    <Button size="icon" variant="ghost" aria-label="Dismiss" onClick={() => dismissMessage(m.id)}><Trash2 className="h-4 w-4" /></Button>
                  </div>
                </li>
              ))}
            </ul>
          )}
      </Card>

      <Card className="border-border/60 p-4">
        <div className="grid gap-4 md:grid-cols-[1fr_240px]">
          <div className="space-y-2">
            <Label>Raw M-Pesa SMS</Label>
            <Textarea
              rows={10}
              value={text}
              onChange={(e) => setText(e.target.value)}
              placeholder={SAMPLE}
              className="font-mono-figure text-xs"
            />
            <p className="text-xs text-muted-foreground">Tip: paste multiple messages separated by blank lines.</p>
          </div>
          <div className="space-y-3">
            <div className="space-y-1.5">
              <Label>Import into account</Label>
              <Select value={accountId} onValueChange={setAccountId}>
                <SelectTrigger><SelectValue placeholder="Select account" /></SelectTrigger>
                <SelectContent>
                  {mpesaAccounts.length === 0 ? (
                    <SelectItem value="none" disabled>Create a cash account first</SelectItem>
                  ) : mpesaAccounts.map((a) => (
                    <SelectItem key={a.id} value={a.id}>{a.name}</SelectItem>
                  ))}
                </SelectContent>
              </Select>
            </div>
            <Button onClick={parse} disabled={parsing} className="w-full gap-2">
              {parsing ? <Loader2 className="h-4 w-4 animate-spin" /> : <TrendingUp className="h-4 w-4" />}
              Parse with AI
            </Button>
            <Button variant="ghost" size="sm" className="w-full" onClick={() => setText(SAMPLE)}>
              Try sample
            </Button>
          </div>
        </div>
      </Card>

      {(errors.length > 0 || warnings.length > 0) && (
        <Card className="space-y-2 border-border/60 p-3 text-xs">
          {errors.length > 0 && (
            <div className="space-y-1">
              <div className="flex items-center gap-2 font-medium text-destructive">
                <AlertCircle className="h-4 w-4" /> {errors.length} row{errors.length > 1 ? "s" : ""} rejected
              </div>
              <ul className="ml-6 list-disc text-muted-foreground">
                {errors.map((e, i) => <li key={i}>{e}</li>)}
              </ul>
            </div>
          )}
          {warnings.length > 0 && (
            <div className="space-y-1">
              <div className="flex items-center gap-2 font-medium text-warning">
                <AlertTriangle className="h-4 w-4" /> {warnings.length} warning{warnings.length > 1 ? "s" : ""}
              </div>
              <ul className="ml-6 list-disc text-muted-foreground">
                {warnings.map((w, i) => <li key={i}>{w}</li>)}
              </ul>
            </div>
          )}
        </Card>
      )}

      {rows.length > 0 && (
        <Card className="overflow-hidden border-border/60">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-border/60 p-3">
            <div className="flex items-center gap-2">
              <AlertCircle className="h-4 w-4 text-warning" />
              <span className="text-sm">Review parsed transactions before saving</span>
            </div>
            {rows.some((r) => r.target === "fuliza") && !fulizaAccount && (
              <span className="text-xs text-warning">
                Fuliza rows detected but no Fuliza debt account exists — create one in Accounts to track them separately.
              </span>
            )}
            <Button size="sm" onClick={confirmAll}
              disabled={batch.isPending || (fulizaCheck?.mismatch && !fulizaAck)}
              className="gap-1.5">
              {batch.isPending ? <Loader2 className="h-4 w-4 animate-spin" /> : <Check className="h-4 w-4" />}
              Confirm & Save ({rows.filter((r) => r.include).length})
            </Button>
          </div>

          {fulizaCheck && (
            <div className={`flex flex-wrap items-start gap-3 border-b border-border/60 p-3 text-xs ${
              fulizaCheck.mismatch ? "bg-warning/10" : "bg-inflow/5"
            }`}>
              {fulizaCheck.mismatch
                ? <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-warning" />
                : <Check className="mt-0.5 h-4 w-4 shrink-0 text-inflow" />}
              <div className="flex-1 space-y-1">
                <div className="font-medium">
                  Fuliza reconciliation {fulizaCheck.mismatch ? "— mismatch detected" : "— matches SMS"}
                </div>
                <div className="text-muted-foreground">
                  SMS reports outstanding <span className="font-mono-figure">{formatKES(fulizaCheck.reported)}</span>;
                  {" "}computed from your data <span className="font-mono-figure">{formatKES(fulizaCheck.computed)}</span>
                  {" "}(difference <span className="font-mono-figure">{formatKES(fulizaCheck.diff)}</span>).
                  {!fulizaCheck.hasAccount && " No Fuliza debt account exists — create one in Accounts."}
                  {fulizaCheck.mismatch && " Likely cause: a Fuliza-related SMS was missed, a prior import was reverted, or manual edits drifted the balance."}
                </div>
                {fulizaCheck.mismatch && (
                  <label className="mt-1 flex items-center gap-2 text-foreground">
                    <input type="checkbox" checked={fulizaAck} onChange={(e) => setFulizaAck(e.target.checked)} />
                    I’ve reviewed and want to import anyway
                  </label>
                )}
              </div>
            </div>
          )}
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-secondary/30 text-xs uppercase tracking-wider text-muted-foreground">
                <tr>
                  <th className="px-3 py-2.5 text-left">Keep</th>
                  <th className="px-3 py-2.5 text-left">Date</th>
                  <th className="px-3 py-2.5 text-left">Counterparty / Purpose</th>
                  <th className="px-3 py-2.5 text-left">Description</th>
                  <th className="px-3 py-2.5 text-left">Type</th>
                  <th className="px-3 py-2.5 text-left">Account routing</th>
                  <th className="px-3 py-2.5 text-left">Category</th>
                  <th className="px-3 py-2.5 text-right">Amount</th>
                  <th className="px-3 py-2.5 text-left">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-border/60">
                {rows.map((r) => (
                  <tr key={r._id} className={r.include ? "" : "opacity-40"}>
                    <td className="px-3 py-2">
                      <Button variant="ghost" size="icon" className="h-7 w-7"
                        onClick={() => update(r._id, { include: !r.include })}>
                        {r.include ? <Check className="h-4 w-4 text-inflow" /> : <X className="h-4 w-4 text-muted-foreground" />}
                      </Button>
                    </td>
                    <td className="px-3 py-2">
                      <Input type="datetime-local" className="h-8 w-44 text-xs"
                        value={isoToLocalInputValue(r.occurred_at)}
                        onChange={(e) => update(r._id, { occurred_at: new Date(e.target.value).toISOString() })} />
                    </td>
                    <td className="px-3 py-2">
                      <Input className="h-8 w-36 text-xs" value={r.counterparty ?? ""}
                        placeholder="Counterparty"
                        onChange={(e) => update(r._id, { counterparty: e.target.value })} />
                      <Input className="mt-1 h-7 w-36 text-[11px]" value={r.purpose ?? ""}
                        placeholder="Purpose / note"
                        onChange={(e) => update(r._id, { purpose: e.target.value })} />
                    </td>
                    <td className="px-3 py-2">
                      <Input className="h-8 w-56 text-xs" value={r.description}
                        onChange={(e) => update(r._id, { description: e.target.value })} />
                      {r.notes && <div className="mt-0.5 text-[10px] text-warning">{r.notes}</div>}
                    </td>
                    <td className="px-3 py-2">
                      <Select value={r.subtype ?? ""} onValueChange={(v) => update(r._id, { subtype: v as Row["subtype"] })}>
                        <SelectTrigger className="h-8 w-32 text-xs"><SelectValue placeholder="—" /></SelectTrigger>
                        <SelectContent>
                          <SelectItem value="expense">Expense</SelectItem>
                          <SelectItem value="income">Income</SelectItem>
                          <SelectItem value="transfer">Transfer</SelectItem>
                          <SelectItem value="loan">Loan</SelectItem>
                          <SelectItem value="receivable">Receivable</SelectItem>
                          <SelectItem value="repayment">Repayment</SelectItem>
                        </SelectContent>
                      </Select>
                    </td>
                    <td className="px-3 py-2">
                      <Select
                        value={r.account_id_override ?? accountId ?? ""}
                        onValueChange={(v) => update(r._id, { account_id_override: v })}
                      >
                        <SelectTrigger className="h-8 w-40 text-xs"><SelectValue /></SelectTrigger>
                        <SelectContent>
                          {accounts.map((a) => (
                            <SelectItem key={a.id} value={a.id}>{a.name}</SelectItem>
                          ))}
                        </SelectContent>
                      </Select>
                      {r.subtype === "transfer" && r.source_account_hint && r.dest_account_hint && (
                        <div className="mt-1 text-[10px] text-muted-foreground">
                          {r.source_account_hint} → {r.dest_account_hint}
                        </div>
                      )}
                    </td>
                    <td className="px-3 py-2">
                      <Select value={r.category_id ?? ""} onValueChange={(v) => update(r._id, { category_id: v })}>
                        <SelectTrigger className="h-8 w-36 text-xs"><SelectValue /></SelectTrigger>
                        <SelectContent>
                          {cats.map((c) => <SelectItem key={c.id} value={c.id}>{c.name}</SelectItem>)}
                        </SelectContent>
                      </Select>
                    </td>
                    <td className="px-3 py-2 text-right">
                      <Input type="number" step="0.01" className={`h-8 w-28 text-right font-mono-figure text-xs ${r.amount >= 0 ? "text-inflow" : "text-outflow"}`}
                        value={r.amount}
                        onChange={(e) => update(r._id, { amount: parseFloat(e.target.value) || 0 })} />
                      <div className="mt-0.5 text-[10px] text-muted-foreground">{formatKES(r.amount, { signed: true })}</div>
                    </td>
                    <td className="px-3 py-2">
                      <label className="flex items-center gap-1.5 text-xs">
                        <input type="checkbox" checked={!!r.pending}
                          onChange={(e) => update(r._id, { pending: e.target.checked })} />
                        Pending
                      </label>
                      <Badge variant={r.confidence >= 0.8 ? "default" : r.confidence >= 0.5 ? "secondary" : "outline"} className="mt-1">
                        {Math.round(r.confidence * 100)}%
                      </Badge>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      )}

      <Card className="border-border/60 p-4">
        <button
          type="button"
          onClick={() => setPhoneOpen((o) => !o)}
          className="flex w-full items-center justify-between gap-2 text-left"
        >
          <h2 className="flex items-center gap-2 font-semibold"><KeyRound className="h-4 w-4" />Phone setup (MacroDroid / Tasker)</h2>
          <ChevronDown className={`h-4 w-4 text-muted-foreground transition-transform ${phoneOpen ? "rotate-180" : ""}`} />
        </button>
        {phoneOpen && (
          <div className="mt-3 space-y-3">
            {key.data ? (
              <>
                <label className="text-xs text-muted-foreground">Web address</label>
                <div className="flex gap-2"><Input readOnly value={ENDPOINT} className="font-mono-figure text-xs" /><Button size="icon" variant="outline" aria-label="Copy address" onClick={() => { navigator.clipboard.writeText(ENDPOINT); toast.success("Copied"); }}><Copy className="h-4 w-4" /></Button></div>
                <label className="text-xs text-muted-foreground">Your private key (keep secret)</label>
                <div className="flex gap-2"><Input readOnly value={key.data} className="font-mono-figure text-xs" /><Button size="icon" variant="outline" aria-label="Copy key" onClick={() => { navigator.clipboard.writeText(key.data!); toast.success("Copied"); }}><Copy className="h-4 w-4" /></Button></div>
                <ol className="list-decimal space-y-1 pl-5 text-sm text-muted-foreground">
                  <li>In MacroDroid add trigger <b>SMS Received</b> from sender <b>MPESA</b>.</li>
                  <li>Add action <b>HTTP Request</b> → POST to the web address above.</li>
                  <li>Add header <code>x-ledger-key</code> with your key.</li>
                  <li>Body (JSON): <code>{`{"message": "[sms_message]", "sender": "[sms_number]"}`}</code></li>
                </ol>
                <Button variant="outline" size="sm" onClick={genKey}>Replace key</Button>
              </>
            ) : (
              <div className="space-y-2">
                <p className="text-sm text-muted-foreground">Generate a private key so your phone can forward M-Pesa SMS straight into this page.</p>
                <Button size="sm" onClick={genKey}>Create my private key</Button>
              </div>
            )}
          </div>
        )}
      </Card>
    </div>
  );
};

export default ImportSMS;
