import { useState } from "react";
import { useNavigate, Navigate, Link } from "react-router-dom";
import { z } from "zod";
import { useAuth } from "@/hooks/useAuth";
import { ApiError } from "@/lib/api";
import { TERMS_VERSION } from "@/lib/legal";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Card } from "@/components/ui/card";
import { Checkbox } from "@/components/ui/checkbox";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/tabs";
import { toast } from "sonner";
import { TrendingUp, Loader2, MailCheck } from "lucide-react";

const schema = z.object({
  email: z.string().trim().email("Invalid email").max(255),
  password: z.string().min(8, "At least 8 characters").max(72),
});

const Auth = () => {
  const { session, loading: authLoading, login, register, verifyEmail, resendVerification } = useAuth();
  const nav = useNavigate();
  const [tab, setTab] = useState<"signin" | "signup">("signin");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [agreed, setAgreed] = useState(false);
  const [loading, setLoading] = useState(false);
  const [resending, setResending] = useState(false);

  // Set once the API says the account needs the emailed code.
  const [pendingEmail, setPendingEmail] = useState<string | null>(null);
  const [code, setCode] = useState("");

  if (!authLoading && session) return <Navigate to="/app" replace />;

  const resend = async (forEmail: string) => {
    setResending(true);
    try {
      await resendVerification(forEmail);
      toast.success("A new code is on its way. Check your inbox and spam folder.");
    } catch (err) {
      toast.error((err as Error).message);
    } finally {
      setResending(false);
    }
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const parsed = schema.safeParse({ email, password });
    if (!parsed.success) {
      toast.error(parsed.error.issues[0].message);
      return;
    }
    if (tab === "signup" && !agreed) {
      toast.error("Please accept the User Agreement to create an account.");
      return;
    }

    setLoading(true);
    try {
      if (tab === "signup") {
        const outcome = await register(parsed.data.email, parsed.data.password);
        if (outcome.verificationRequired) {
          setPendingEmail(parsed.data.email);
          setPassword("");
          toast.success("Account created. Enter the code we emailed you.");
          return;
        }
        toast.success("Account created. Welcome!");
        nav("/app", { replace: true });
      } else {
        await login(parsed.data.email, parsed.data.password);
        nav("/app", { replace: true });
      }
    } catch (err) {
      const error = err as ApiError;
      if (tab === "signin" && error.code === "EMAIL_NOT_VERIFIED") {
        setPendingEmail(parsed.data.email);
        toast.error("Verify your email first — enter the code we sent you.");
      } else {
        toast.error(error.message);
      }
    } finally {
      setLoading(false);
    }
  };

  const submitCode = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!pendingEmail) return;
    if (!/^\d{6}$/.test(code.trim())) {
      toast.error("Enter the 6-digit code from the email.");
      return;
    }
    setLoading(true);
    try {
      await verifyEmail(pendingEmail, code.trim());
      toast.success("Email verified. Welcome!");
      nav("/app", { replace: true });
    } catch (err) {
      toast.error((err as Error).message);
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="relative flex min-h-screen items-center justify-center overflow-hidden p-4">
      <div className="pointer-events-none absolute -top-40 left-1/2 h-[500px] w-[800px] -translate-x-1/2 rounded-full bg-primary/10 blur-3xl" />
      <div className="relative w-full max-w-md">
        <div className="mb-8 flex items-center justify-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-gradient-primary shadow-glow">
            <TrendingUp className="h-5 w-5 text-primary-foreground" />
          </div>
          <div>
            <h1 className="font-display text-2xl font-semibold tracking-tight">Ledger</h1>
            <p className="text-xs text-muted-foreground">Personal financial intelligence</p>
          </div>
        </div>

        {pendingEmail ? (
          <Card className="border-border/60 bg-card/80 p-6 shadow-card backdrop-blur">
            <div className="mb-4 flex h-11 w-11 items-center justify-center rounded-xl border border-primary/20 bg-primary/5">
              <MailCheck className="h-5 w-5 text-primary" />
            </div>
            <h2 className="font-display text-lg font-semibold">Enter your verification code</h2>
            <p className="mt-2 text-sm leading-6 text-muted-foreground">
              We sent a 6-digit code to{" "}
              <span className="font-medium text-foreground">{pendingEmail}</span>. It expires in 15
              minutes.
            </p>
            <form onSubmit={submitCode} className="mt-5 space-y-4">
              <div className="space-y-2">
                <Label htmlFor="code">Code</Label>
                <Input
                  id="code"
                  inputMode="numeric"
                  autoComplete="one-time-code"
                  maxLength={6}
                  value={code}
                  onChange={(e) => setCode(e.target.value.replace(/\D/g, ""))}
                  className="text-center font-mono text-lg tracking-[0.4em]"
                  required
                />
              </div>
              <Button type="submit" className="w-full" disabled={loading}>
                {loading && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                Verify and continue
              </Button>
            </form>
            <div className="mt-4 flex items-center justify-between text-xs">
              <button
                type="button"
                className="font-medium text-primary hover:underline disabled:opacity-50"
                disabled={resending}
                onClick={() => resend(pendingEmail)}
              >
                {resending ? "Sending…" : "Resend code"}
              </button>
              <button
                type="button"
                className="text-muted-foreground hover:text-foreground"
                onClick={() => {
                  setPendingEmail(null);
                  setCode("");
                }}
              >
                Back
              </button>
            </div>
          </Card>
        ) : (
          <Card className="border-border/60 bg-card/80 p-6 shadow-card backdrop-blur">
            <Tabs value={tab} onValueChange={(v) => setTab(v as "signin" | "signup")}>
              <TabsList className="grid w-full grid-cols-2">
                <TabsTrigger value="signin">Sign in</TabsTrigger>
                <TabsTrigger value="signup">Create account</TabsTrigger>
              </TabsList>
              <form onSubmit={submit} className="mt-6 space-y-4">
                <div className="space-y-2">
                  <Label htmlFor="email">Email</Label>
                  <Input
                    id="email"
                    type="email"
                    autoComplete="email"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    required
                  />
                </div>
                <div className="space-y-2">
                  <Label htmlFor="password">Password</Label>
                  <Input
                    id="password"
                    type="password"
                    autoComplete={tab === "signin" ? "current-password" : "new-password"}
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    required
                  />
                  {tab === "signup" && (
                    <p className="text-xs text-muted-foreground">Minimum 8 characters.</p>
                  )}
                </div>
                {tab === "signup" && (
                  <label
                    htmlFor="terms"
                    className="flex cursor-pointer items-start gap-2.5 rounded-lg border border-border/70 p-3 text-xs leading-5 text-muted-foreground"
                  >
                    <Checkbox
                      id="terms"
                      checked={agreed}
                      onCheckedChange={(value) => setAgreed(value === true)}
                      className="mt-0.5"
                    />
                    <span>
                      I have read and accept the{" "}
                      <Link to="/terms" className="font-medium text-primary hover:underline">
                        User Agreement and Privacy Notice
                      </Link>
                      .
                    </span>
                  </label>
                )}
                <Button type="submit" className="w-full" disabled={loading}>
                  {loading && <Loader2 className="mr-2 h-4 w-4 animate-spin" />}
                  {tab === "signin" ? "Sign in" : "Create account"}
                </Button>
                {tab === "signin" && (
                  <p className="text-center text-xs text-muted-foreground">
                    Need a verification code?{" "}
                    <button
                      type="button"
                      className="font-medium text-primary hover:underline disabled:opacity-50"
                      disabled={resending || !email}
                      onClick={() => resend(email.trim().toLowerCase())}
                    >
                      Resend it
                    </button>
                  </p>
                )}
              </form>
              <TabsContent value="signin" />
              <TabsContent value="signup" />
            </Tabs>
          </Card>
        )}

        <p className="mt-6 text-center text-xs text-muted-foreground">
          Your financial data is private and encrypted. AI never modifies data without confirmation.
        </p>
        <p className="mt-3 text-center text-xs">
          <Link to="/Documentation" className="text-primary hover:underline">
            Read the documentation
          </Link>
          <span className="mx-2 text-muted-foreground">·</span>
          <Link to="/terms" className="text-primary hover:underline">
            User Agreement
          </Link>
          <span className="mx-2 text-muted-foreground">·</span>
          <span className="text-muted-foreground">Terms v{TERMS_VERSION}</span>
        </p>
      </div>
    </div>
  );
};

export default Auth;
