import { Link, useLocation } from "react-router-dom";
import { useEffect } from "react";
import { ArrowLeft, LayoutDashboard, Smartphone } from "lucide-react";
import { Button } from "@/components/ui/button";

const NotFound = () => {
  const location = useLocation();

  useEffect(() => {
    console.error("404 Error: User attempted to access non-existent route:", location.pathname);
  }, [location.pathname]);

  return (
    <main className="flex min-h-screen items-center justify-center bg-background px-4 py-16">
      <div className="w-full max-w-lg text-center">
        <p className="font-mono-figure text-sm font-semibold uppercase tracking-[0.2em] text-primary">
          Error 404
        </p>
        <h1 className="mt-3 font-display text-7xl font-semibold tracking-tight md:text-8xl">404</h1>
        <h2 className="mt-4 font-display text-2xl font-semibold md:text-3xl">
          This site page does not exist
        </h2>
        <p className="mt-3 text-base leading-7 text-muted-foreground">
          The link may be old, or the address may have a typo. Check the address, or go back to a
          page that works.
        </p>
        <p className="mt-2 break-all font-mono-figure text-xs text-muted-foreground">
          {location.pathname}
        </p>
        <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
          <Button asChild>
            <Link to="/">
              <ArrowLeft className="h-4 w-4" /> Back to home
            </Link>
          </Button>
          <Button asChild variant="outline">
            <Link to="/app">
              <LayoutDashboard className="h-4 w-4" /> Open dashboard
            </Link>
          </Button>
          <Button asChild variant="ghost">
            <Link to="/apps">
              <Smartphone className="h-4 w-4" /> Get the Android app
            </Link>
          </Button>
        </div>
      </div>
    </main>
  );
};

export default NotFound;
