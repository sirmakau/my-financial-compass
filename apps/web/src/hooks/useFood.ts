import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { useAuth } from "@/hooks/useAuth";
import { useCategories, useCreateTransaction } from "@/hooks/useFinance";

export type MealType = "breakfast" | "lunch" | "supper";
export type ComboCategory = "survival" | "fast" | "healthy" | "luxury" | "street" | "gym";

export type MealCombo = {
  id: string;
  user_id: string;
  name: string;
  meal_type: MealType;
  category: ComboCategory;
  cost: number;
  items: string[];
  created_at: string;
};

interface ApiCombo {
  id: string;
  name: string;
  mealType?: MealType;
  meal_type?: MealType;
  category: ComboCategory;
  cost: number;
  items: string[];
}

const toCombo = (row: ApiCombo): MealCombo => ({
  id: row.id,
  user_id: "",
  name: row.name,
  meal_type: (row.mealType ?? row.meal_type ?? "lunch") as MealType,
  category: row.category,
  cost: Number(row.cost),
  items: Array.isArray(row.items) ? row.items : [],
  created_at: new Date().toISOString(),
});

export const useCombos = () => {
  const { user } = useAuth();
  return useQuery({
    enabled: !!user,
    queryKey: ["meal_combos", user?.id],
    queryFn: async (): Promise<MealCombo[]> => {
      const data = await api<{ combos: ApiCombo[] }>("/food/combos");
      return data.combos.map(toCombo).sort((a, b) => a.cost - b.cost);
    },
  });
};

export const useEnsureFoodSeed = () => {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      const data = await api<{ inserted: number }>("/food/ensure-seed", { method: "POST" });
      return data.inserted;
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["meal_combos"] });
    },
  });
};

export const useLogMealAsTxn = () => {
  const qc = useQueryClient();
  const { data: categories = [] } = useCategories();
  const createTransaction = useCreateTransaction();

  return useMutation({
    mutationFn: async (input: { combo: MealCombo; account_id: string }) => {
      const foodCategory = categories.find((c) => c.name === "Food & Drinks");
      await createTransaction.mutateAsync({
        account_id: input.account_id,
        category_id: foodCategory?.id ?? null,
        amount: -Math.abs(input.combo.cost),
        occurred_at: new Date().toISOString(),
        description: input.combo.name,
        source: "manual",
      });
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["transactions"] });
      qc.invalidateQueries({ queryKey: ["accounts"] });
    },
  });
};
