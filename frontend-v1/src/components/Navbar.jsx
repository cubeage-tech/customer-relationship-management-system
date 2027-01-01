import { useState } from "react";
import { Link, NavLink, useLocation } from "react-router-dom";
import RoutePath from "../core/constants/routes.constant";

const navLinks = [
  { label: "Home", to: RoutePath.HOME },
  { label: "About", to: RoutePath.ABOUT },
  { label: "Plans", to: RoutePath.PLANS },
  { label: "Contact", to: RoutePath.CONTACT },
];

const Navbar = () => {
  const [menuOpen, setMenuOpen] = useState(false);
  const { pathname } = useLocation();
  const isMarketingPage = [RoutePath.HOME, RoutePath.ABOUT, RoutePath.PLANS, RoutePath.CONTACT].includes(pathname);

  return (
    <nav
      aria-label="Main navigation"
      className={`${isMarketingPage ? "public-site-chrome sticky top-0 z-40 bg-surface/95 backdrop-blur-sm" : "bg-surface"} border-b border-border shadow-soft`}
    >
      <div className={`mx-auto flex w-full max-w-7xl items-center justify-between ${isMarketingPage ? "gap-3 px-4 py-3 sm:px-6" : "px-6 py-3"}`}>
        {/* Logo */}
        <Link
          to={RoutePath.HOME}
          className={isMarketingPage
            ? "flex shrink-0 items-center gap-3 rounded-lg focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-ring"
            : "flex items-center gap-3"}
        >
          <div className="flex size-10 items-center justify-center rounded-full gradient-primary shadow-glow">
            <svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none" 
            stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" 
            className="lucide lucide-sparkles h-5 w-5 text-primary-foreground" aria-hidden="true"
             data-tsd-source="/src/components/marketing/SiteChrome.tsx:21:15">
              <path d="M11.017 2.814a1 1 0 0 1 1.966 0l1.051 5.558a2 2 0 0 0 1.594 1.594l5.558 1.051a1 1 0 0 1 0 1.966l-5.558 1.051a2 2 0 0 0-1.594 1.594l-1.051 5.558a1 1 0 0 1-1.966 0l-1.051-5.558a2 2 0 0 0-1.594-1.594l-5.558-1.051a1 1 0 0 1 0-1.966l5.558-1.051a2 2 0 0 0 1.594-1.594z"></path><path d="M20 2v4"></path><path d="M22 4h-4"></path><circle cx="4" cy="20" r="2"></circle></svg>
          </div>
          <div className="flex flex-col leading-tight">
            <span className="text-sm font-bold text-foreground">SmartCRM AI</span>
            <span className="text-xs text-muted-foreground">Enterprise Suite</span>
          </div>
        </Link>

        {/* Desktop Nav Links */}
        <div className={`hidden items-center gap-1 ${isMarketingPage ? "lg:flex" : "md:flex"}`}>
          {navLinks.map(({ label, to }) => (
            <NavLink
              key={to}
              to={to}
              end
              className={({ isActive }) =>
                `${isMarketingPage ? "public-nav-link px-3 py-2 lg:px-3 xl:px-4" : "px-4 py-2"} rounded-full text-sm transition-colors duration-200 ${
                  isActive
                    ? "bg-secondary text-secondary-foreground font-medium"
                    : "text-muted-foreground hover:bg-secondary hover:text-secondary-foreground"
                }`
              }
            >
              {label}
            </NavLink>
          ))}
        </div>

        {/* Desktop CTA Buttons */}
        <div className={`hidden items-center gap-2 ${isMarketingPage ? "lg:flex xl:gap-3" : "md:flex md:gap-3"}`}>
          <Link
            to={RoutePath.LOGIN}
            className={`${isMarketingPage ? "px-4" : "px-5"} rounded-full border border-border py-2 text-sm font-medium text-foreground transition-colors duration-200 hover:bg-secondary xl:px-5`}
          >
            Login
          </Link>
          <Link
            to={RoutePath.SIGNUP}
            className={`${isMarketingPage ? "px-4" : "px-5"} rounded-full py-2 text-sm font-medium gradient-primary text-primary-foreground transition-opacity duration-200 hover:opacity-90 xl:px-5`}
          >
            Start free trial
          </Link>
        </div>

        {/* Hamburger Button */}
        <button
          type="button"
          className={`flex flex-col items-center justify-center gap-1.5 ${isMarketingPage
            ? "size-10 shrink-0 rounded-lg text-foreground transition-colors duration-200 hover:bg-secondary focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring lg:hidden"
            : "h-9 w-9 transition-colors duration-300 md:hidden"}`}
          onClick={() => setMenuOpen((prev) => !prev)}
          aria-expanded={menuOpen}
          aria-controls={isMarketingPage ? "marketing-mobile-menu" : undefined}
          aria-label={menuOpen ? "Close menu" : "Open menu"}
        >
          <span className={`block h-0.5 w-6 bg-foreground transition-transform ${isMarketingPage ? "duration-200" : "duration-300"} ${menuOpen ? "translate-y-2 rotate-45" : ""}`} />
          <span className={`block h-0.5 w-6 bg-foreground transition-opacity ${isMarketingPage ? "duration-200" : "duration-300"} ${menuOpen ? "opacity-0" : ""}`} />
          <span className={`block h-0.5 w-6 bg-foreground transition-transform ${isMarketingPage ? "duration-200" : "duration-300"} ${menuOpen ? "-translate-y-2 -rotate-45" : ""}`} />
        </button>
      </div>

      {/* Mobile Menu */}
      {isMarketingPage ? (
        <div
          id="marketing-mobile-menu"
          className="public-mobile-menu lg:hidden"
          data-open={menuOpen}
          aria-hidden={!menuOpen}
          inert={!menuOpen}
          onKeyDown={(event) => {
            if (event.key === "Escape") setMenuOpen(false);
          }}
        >
          <div className="public-mobile-menu__inner">
            <div className="flex flex-col gap-2 border-t border-border bg-surface px-4 py-4 sm:px-6">
              {navLinks.map(({ label, to }) => (
                <NavLink
                  key={to}
                  to={to}
                  end
                  onClick={() => setMenuOpen(false)}
                  tabIndex={menuOpen ? undefined : -1}
                  className={({ isActive }) =>
                    `public-nav-link rounded-full px-4 py-2 text-sm transition-colors duration-200 ${
                      isActive
                        ? "bg-secondary text-secondary-foreground font-medium"
                        : "text-muted-foreground hover:bg-secondary hover:text-secondary-foreground"
                    }`
                  }
                >
                  {label}
                </NavLink>
              ))}
              <div className="mt-2 flex flex-col gap-2">
                <Link
                  to={RoutePath.LOGIN}
                  onClick={() => setMenuOpen(false)}
                  tabIndex={menuOpen ? undefined : -1}
                  className="rounded-full border border-border px-5 py-2 text-center text-sm font-medium text-foreground transition-colors duration-200 hover:bg-secondary"
                >
                  View Dashboard
                </Link>
                <Link
                  to={RoutePath.SIGNUP}
                  onClick={() => setMenuOpen(false)}
                  tabIndex={menuOpen ? undefined : -1}
                  className="rounded-full px-5 py-2 text-center text-sm font-medium gradient-primary text-primary-foreground transition-opacity duration-200 hover:opacity-90"
                >
                  Start free trial
                </Link>
              </div>
            </div>
          </div>
        </div>
      ) : menuOpen ? (
        <div className="md:hidden flex flex-col gap-2 border-t border-border bg-surface px-6 py-4">
          {navLinks.map(({ label, to }) => (
            <NavLink
              key={to}
              to={to}
              end
              onClick={() => setMenuOpen(false)}
              className={({ isActive }) =>
                `rounded-full px-4 py-2 text-sm transition-colors duration-200 ${
                  isActive
                    ? "bg-secondary text-secondary-foreground font-medium"
                    : "text-muted-foreground hover:bg-secondary hover:text-secondary-foreground"
                }`
              }
            >
              {label}
            </NavLink>
          ))}
          <div className="mt-2 flex flex-col gap-2">
            <Link
              to={RoutePath.LOGIN}
              onClick={() => setMenuOpen(false)}
              className="rounded-full border border-border px-5 py-2 text-center text-sm font-medium text-foreground transition-colors duration-200 hover:bg-secondary"
            >
              View Dashboard
            </Link>
            <Link
              to={RoutePath.SIGNUP}
              onClick={() => setMenuOpen(false)}
              className="rounded-full px-5 py-2 text-center text-sm font-medium gradient-primary text-primary-foreground transition-opacity duration-200 hover:opacity-90"
            >
              Start free trial
            </Link>
          </div>
        </div>
      ) : null}
    </nav>
  );
};

export default Navbar;
