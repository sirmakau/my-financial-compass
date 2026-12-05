import { z } from "zod";

const emailSchema = z.string().trim().toLowerCase().email("Invalid email").max(255);
const passwordSchema = z.string().min(8, "At least 8 characters").max(72);

const deviceSchema = z.object({
  id: z.string().trim().min(1).max(128),
  platform: z.string().trim().max(32).optional(),
  label: z.string().trim().max(64).optional(),
});

const refreshTokenSchema = z.string().min(20).max(512);

export const registerSchema = z.object({
  email: emailSchema,
  password: passwordSchema,
  device: deviceSchema.optional(),
});

export const loginSchema = z.object({
  email: emailSchema,
  password: passwordSchema,
  device: deviceSchema.optional(),
});

export const refreshSchema = z.object({
  refreshToken: refreshTokenSchema,
  device: deviceSchema.optional(),
});

export const logoutSchema = z.object({
  refreshToken: refreshTokenSchema,
});

export type RegisterInput = z.infer<typeof registerSchema>;
export type LoginInput = z.infer<typeof loginSchema>;
export type RefreshInput = z.infer<typeof refreshSchema>;
export type LogoutInput = z.infer<typeof logoutSchema>;
