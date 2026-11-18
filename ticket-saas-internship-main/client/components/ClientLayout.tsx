"use client";

import React, { useEffect, useState } from "react";
import { usePathname, useRouter } from "next/navigation";
import { useAuth } from "@/lib/AuthContext";
import Sidebar from "./Sidebar";

const ClientLayout = ({ children }: { children: React.ReactNode }) => {
  const pathname = usePathname();
  const router = useRouter();
  const { isAuthenticated, isLoading } = useAuth();
  const [isReady, setIsReady] = useState(false);

  // Only the login page can be opened without logging in
  const isPublicPage = pathname === "/login";
  // These pages are shown without the sidebar
  const isFullScreenPage = pathname === "/login" || pathname === "/setup-project";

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

  return isFullScreenPage ? (
    children
  ) : (
    <div className="flex min-h-screen bg-white">
      <Sidebar />
      <main className="flex-1 overflow-x-hidden">{children}</main>
    </div>
  );
};

export default ClientLayout;