import { Link } from "react-router-dom";
import { ArrowLeft, ShieldCheck } from "lucide-react";

import { PublicNavbar } from "@/components/PublicNavbar";
import { TERMS_VERSION as VERSION } from "@/lib/legal";

const UPDATED = "10 December 2026";

const Section = ({
  id,
  title,
  children,
}: {
  id: string;
  title: string;
  children: React.ReactNode;
}) => (
  <section id={id} className="scroll-mt-24">
    <h2 className="mb-3 font-display text-xl font-semibold tracking-tight text-foreground">
      {title}
    </h2>
    <div className="space-y-4 text-sm leading-7 text-muted-foreground md:text-[15px]">
      {children}
    </div>
  </section>
);

const Terms = () => (
  <div className="min-h-screen bg-background">
    <PublicNavbar />

    <main className="mx-auto max-w-3xl px-4 pb-20 pt-10 lg:px-8 lg:pt-14">
      <Link
        to="/auth"
        className="mb-8 inline-flex items-center gap-2 text-sm text-muted-foreground transition-colors hover:text-foreground"
      >
        <ArrowLeft className="h-4 w-4" />
        Back to sign in
      </Link>

      <header className="mb-10 border-b border-border/60 pb-8">
        <div className="mb-3 flex items-center gap-2 text-xs font-semibold uppercase tracking-[0.15em] text-primary">
          <ShieldCheck className="h-4 w-4" />
          User agreement
        </div>
        <h1 className="font-display text-3xl font-bold tracking-tight text-foreground md:text-4xl">
          Terms of Use &amp; Privacy Notice
        </h1>
        <p className="mt-3 text-sm text-muted-foreground">
          Ledger – My Financial Compass. Version {VERSION}, last updated {UPDATED}.
        </p>
      </header>

      <div className="space-y-10">
        <Section id="acceptance" title="1. Accepting this agreement">
          <p>
            By creating an account you accept these terms. If you do not accept
            them, do not create an account and do not use the service. You must
            be at least 18 years old and legally able to enter into a contract.
          </p>
        </Section>

        <Section id="service" title="2. What the service is">
          <p>
            Ledger is a personal bookkeeping tool. It records the accounts and
            transactions you enter, and it can read M-Pesa transaction messages
            from your own phone so you do not have to type them by hand.
          </p>
          <p>
            Ledger is <strong className="text-foreground">not</strong> a bank, a
            payment provider, a lender, an investment adviser or a licensed
            financial adviser. Nothing in the app is financial, tax, legal or
            investment advice. Figures and insights are estimates derived from
            the data you supply and may be wrong. Verify anything important
            against your official M-Pesa statement or bank statements.
          </p>
        </Section>

        <Section id="your-account" title="3. Your account">
          <p>
            You are responsible for the accuracy of the email address you sign
            up with, for keeping your password secret, and for activity under
            your account. Tell us promptly if you believe your account has been
            compromised.
          </p>
          <p>
            We may suspend or close an account that is used to break the law, to
            attack the service, or to store someone else&rsquo;s financial data
            without their permission.
          </p>
        </Section>

        <Section id="sms-data" title="4. Reading M-Pesa messages on your phone">
          <p>
            The Android app can forward M-Pesa SMS messages and M-Pesa app
            notifications to your Ledger account. It does this only after you
            grant the specific Android permissions and, for notifications, the
            notification-access setting. Only messages and notifications from
            the M-Pesa sources you enable are read; everything else is ignored.
          </p>
          <p>
            Forwarded message text is stored on our server so it can be turned
            into ledger entries and reviewed by you. It is linked to your
            account and is not sold or shared for advertising. You can stop
            forwarding at any time by revoking the permission or signing out of
            the app.
          </p>
          <p>
            M-Pesa messages contain personal and financial information. Treat
            access to your phone and your Ledger account as sensitive, and do
            not use the feature on a device you do not control.
          </p>
        </Section>

        <Section id="acceptable-use" title="5. Acceptable use">
          <p>You agree not to:</p>
          <ul className="ml-5 list-disc space-y-2">
            <li>use the service to commit fraud, money laundering or any other offence;</li>
            <li>upload another person&rsquo;s financial data without their consent;</li>
            <li>attempt to access other users&rsquo; accounts or data;</li>
            <li>probe, overload or disrupt the service or its infrastructure;</li>
            <li>resell or redistribute the service without written permission.</li>
          </ul>
        </Section>

        <Section id="privacy" title="6. Privacy and your data">
          <p>
            We collect the email address and password you sign up with (the
            password is stored only as a one-way hash by our authentication
            provider), the accounts and transactions you create, and any message
            text you choose to forward.
          </p>
          <p>
            We use this data to provide the service: to authenticate you, to
            display your ledger, and to turn forwarded messages into draft
            entries. We do not sell your personal data. We disclose data only
            where you ask us to, where a service provider processes it on our
            behalf to run the app, or where the law requires it.
          </p>
          <p>
            You can delete individual transactions and accounts in the app. To
            delete your whole account and the data attached to it, contact us
            from the email address you registered with.
          </p>
        </Section>

        <Section id="availability" title="7. Availability and changes">
          <p>
            The service is provided &ldquo;as is&rdquo;. It may be unavailable
            during maintenance, outages or third-party failures, and features
            may change or be withdrawn. We may update these terms; material
            changes will be reflected by a new version date on this page, and
            continued use after a change means you accept the updated terms.
          </p>
        </Section>

        <Section id="liability" title="8. Limitation of liability">
          <p>
            To the extent permitted by law, we are not liable for indirect or
            consequential loss, or for loss arising from decisions you make
            using figures produced by the app. Nothing here excludes liability
            that cannot lawfully be excluded.
          </p>
        </Section>

        <Section id="contact" title="9. Contact">
          <p>
            Questions about these terms, your data or account deletion can be
            raised through the project repository at{" "}
            <a
              href="https://github.com/sirmakau/my-financial-compass"
              target="_blank"
              rel="noopener noreferrer"
              className="font-medium text-primary underline decoration-primary/30 underline-offset-4 hover:decoration-primary"
            >
              github.com/sirmakau/my-financial-compass
            </a>
            .
          </p>
        </Section>
      </div>

      <footer className="mt-14 flex flex-wrap items-center justify-between gap-4 border-t border-border/60 pt-6">
        <p className="text-xs text-muted-foreground">
          Version {VERSION} · Updated {UPDATED}
        </p>
        <Link
          to="/auth"
          className="inline-flex items-center gap-2 rounded-lg bg-primary px-4 py-2.5 text-sm font-semibold text-primary-foreground transition-opacity hover:opacity-90"
        >
          Back to sign in
        </Link>
      </footer>
    </main>
  </div>
);

export default Terms;
