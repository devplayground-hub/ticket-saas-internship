"use client";

import React, { useEffect, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import { Menu } from "lucide-react";
import { useAuth } from "@/lib/AuthContext";
import Sidebar from "./Sidebar";

const ClientLayout = ({ children }: { children: React.ReactNode }) => {
  const pathname = usePathname();
  const router = useRouter();
  const { isAuthenticated, isLoading } = useAuth();
  const [isReady, setIsReady] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);

  // Only the login page can be opened without logging in
  const isPublicPage = pathname === "/login";
  // These pages are shown without the sidebar
  const isFullScreenPage = pathname === "/login" || pathname === "/setup-project";

  // Close the mobile menu when the page changes
  useEffect(() => {
    setMenuOpen(false);
  }, [pathname]);

  useEffect(() => {
    // Wait until the saved login has been read from localStorage
    if (isLoading) return;

    if (!isAuthenticated && !isPublicPage) {
      router.push("/login");
    }

    if (isAuthenticated && pathname === "/login") {
      router.push("/");
    }

    setIsReady(true);
  }, [isAuthenticated, isLoading, isPublicPage, pathname, router]);

  const isRedirecting =
    (!isAuthenticated && !isPublicPage) ||
    (isAuthenticated && pathname === "/login");

  if (isLoading || !isReady || isRedirecting) {
    return <div className="h-screen w-screen bg-white" />;
  }

  if (isFullScreenPage) return children;

  return (
    <div className="flex min-h-screen flex-col bg-white lg:flex-row">
      {/* Top bar for mobile and tablet */}
      <header className="sticky top-0 z-30 flex items-center gap-3 border-b bg-[#F4F5F7] p-3 lg:hidden">
        <button aria-label="Open menu" onClick={() => setMenuOpen(true)}>
          <Menu className="h-6 w-6 text-[#172B4D]" />
        </button>
        <span className="font-bold text-[#172B4D]">Jira Clone</span>
      </header>

      {/* Dark background behind the open menu */}
      {menuOpen && (
        <div
          className="fixed inset-0 z-30 bg-black/40 lg:hidden"
          onClick={() => setMenuOpen(false)}
        />
      )}

      <div
        className={`${menuOpen ? "block" : "hidden"} fixed inset-y-0 left-0 z-40 overflow-y-auto lg:static lg:block`}
      >
        <Sidebar />
      </div>

      <main className="min-w-0 flex-1 overflow-x-hidden">{children}</main>
    </div>
  );
};

export default ClientLayout;