import { Link, useLocation } from "react-router-dom";
import RoutePath from "../core/constants/routes.constant";

const Footer = () => {
  const { pathname } = useLocation();
  const isMarketingPage = [RoutePath.HOME, RoutePath.ABOUT, RoutePath.PLANS, RoutePath.CONTACT].includes(pathname);

  return (
    <footer className={`${isMarketingPage ? "" : "shadow-soft"} border-t border-border bg-surface`}>
      <div className={`mx-auto flex w-full max-w-7xl flex-col items-center justify-between gap-3 ${isMarketingPage ? "px-4 py-6 sm:flex-row sm:px-6" : "px-6 py-4 sm:flex-row"}`}>
        <p className={`text-sm text-muted-foreground ${isMarketingPage ? "text-center sm:text-left" : ""}`}>
          © {new Date().getFullYear()} SmartCRM AI · Built for revenue teams
        </p>

        <nav aria-label="Footer navigation" className="flex flex-nowrap items-center justify-center gap-1">
          {[
            { label: "Home", to: RoutePath.HOME },
            { label: "About", to: RoutePath.ABOUT },
            { label: "Plans", to: RoutePath.PLANS },
            { label: "Contact", to: RoutePath.CONTACT },
          ].map(({ label, to }) => (
            <Link
              key={to}
              to={to}
              className="rounded-full px-2 py-2 text-sm text-muted-foreground transition-colors duration-200 hover:bg-secondary hover:text-secondary-foreground sm:px-4"
            >
              {label}
            </Link>
          ))}
        </nav>
      </div>
    </footer>
  );
};

export default Footer;
