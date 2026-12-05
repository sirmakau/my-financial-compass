CREATE TABLE "sms_inbox" (
	"id" uuid PRIMARY KEY DEFAULT gen_random_uuid() NOT NULL,
	"user_id" uuid NOT NULL,
	"body" text NOT NULL,
	"sender" text,
	"status" text DEFAULT 'pending' NOT NULL,
	"received_at" timestamp with time zone DEFAULT now() NOT NULL,
	"processed_at" timestamp with time zone
);
--> statement-breakpoint
CREATE TABLE "sms_webhook_keys" (
	"user_id" uuid PRIMARY KEY NOT NULL,
	"token" text NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
ALTER TABLE "sms_inbox" ADD CONSTRAINT "sms_inbox_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "sms_webhook_keys" ADD CONSTRAINT "sms_webhook_keys_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "sms_inbox_user_id_idx" ON "sms_inbox" USING btree ("user_id");--> statement-breakpoint
CREATE INDEX "sms_inbox_status_idx" ON "sms_inbox" USING btree ("status");--> statement-breakpoint
CREATE UNIQUE INDEX "sms_webhook_keys_token_unique" ON "sms_webhook_keys" USING btree ("token");