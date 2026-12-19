export type FinancialAccount = {
  type: "cash" | "investment" | "debt" | "receivable";
  balance: number | string | null;
  name: string;
  subtype: string | null;
};

export const isFuliza = (account: Pick<FinancialAccount, "name" | "subtype">): boolean =>
  /fuliza/i.test(account.name) || /fuliza/i.test(account.subtype ?? "");

const amount = (balance: FinancialAccount["balance"]): number => Number(balance) || 0;

export const calculateFinancialTotals = (accounts: FinancialAccount[]) => {
  const totalCash = accounts
    .filter((a) => a.type === "cash")
    .reduce((sum, a) => sum + amount(a.balance), 0);
  const totalInvestments = accounts
    .filter((a) => a.type === "investment")
    .reduce((sum, a) => sum + amount(a.balance), 0);
  const totalReceivables = accounts
    .filter((a) => a.type === "receivable")
    .reduce((sum, a) => sum + amount(a.balance), 0);
  const totalDebt = accounts
    .filter((a) => a.type === "debt")
    .reduce((sum, a) => sum + Math.abs(amount(a.balance)), 0);
  const externalDebt = accounts
    .filter((a) => a.type === "debt" && !isFuliza(a))
    .reduce((sum, a) => sum + Math.abs(amount(a.balance)), 0);

  return {
    totalCash,
    totalInvestments,
    totalReceivables,
    totalDebt,
    externalDebt,
    netWorth: totalCash + totalInvestments + totalReceivables - externalDebt,
  };
};

/**
 * M-Pesa cash and Fuliza describe the same money: a negative M-Pesa balance is
 * Fuliza borrowing, so the Fuliza debt must show at least that amount
 * (M-Pesa -308 → Fuliza 308 owed). With no Fuliza debt the M-Pesa balance can
 * never be negative. Mirrors the server's reconcileMpesaFuliza.
 */
export const reconcileMpesaFuliza = (
  cash: number,
  fulizaOwed: number,
  hasFuliza: boolean,
): { cash: number; fulizaOwed: number; available: number } => {
  const owed = hasFuliza
    ? Math.max(Math.abs(fulizaOwed), Math.max(0, -cash))
    : Math.abs(fulizaOwed);
  const mpesaCash = owed === 0 ? Math.max(0, cash) : cash;
  const available = mpesaCash < 0 ? Math.min(0, mpesaCash + owed) : mpesaCash - owed;
  return { cash: mpesaCash, fulizaOwed: owed, available };
};

export const calculateMpesaAvailable = (
  cash: number,
  fulizaOwed: number,
  hasFuliza = fulizaOwed > 0,
): number => reconcileMpesaFuliza(cash, fulizaOwed, hasFuliza).available;
