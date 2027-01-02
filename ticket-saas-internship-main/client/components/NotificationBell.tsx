"use client";

import { Bell } from "lucide-react";
import { useCallback, useEffect, useState } from "react";
import axiosInstance from "@/lib/Axiosinstance";
import { useAuth } from "@/lib/AuthContext";

type Notif = {
  id: string;
  message: string;
  type: string;
  read: boolean;
  createdAt: string;
};

const NotificationBell = () => {
  const { user } = useAuth();
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<Notif[]>([]);

  const load = useCallback(async () => {
    try {
      const res = await axiosInstance.get("/api/notifications");
      setItems(Array.isArray(res.data) ? res.data : []);
    } catch (err) {
      console.error("Notifications load failed", err);
    }
  }, []);

  // First load, then every 20 seconds, and again when the tab gets focus
  useEffect(() => {
    if (!user) return;
    load();
    const timer = setInterval(load, 20000);
    window.addEventListener("focus", load);
    return () => {
      clearInterval(timer);
      window.removeEventListener("focus", load);
    };
  }, [user?.id, load]);

  const unread = items.filter((n) => !n.read).length;

  const markRead = async (n: Notif) => {
    if (n.read) return;
    setItems((prev) => prev.map((i) => (i.id === n.id ? { ...i, read: true } : i)));
    try {
      await axiosInstance.put(`/api/notifications/${n.id}/read`);
    } catch (err) {
      console.error(err);
      load();
    }
  };

  const markAllRead = async () => {
    setItems((prev) => prev.map((i) => ({ ...i, read: true })));
    try {
      await axiosInstance.put("/api/notifications/read-all");
    } catch (err) {
      console.error(err);
      load();
    }
  };

  return (
    <div className="relative">
      <button
        onClick={() => setOpen(!open)}
        className="relative rounded p-2 hover:bg-[#EBECF0]"
        aria-label="Notifications"
      >
        <Bell className="h-5 w-5 text-[#42526E]" />
        {unread > 0 && (
          <span className="absolute -right-0.5 -top-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-bold text-white">
            {unread > 9 ? "9+" : unread}
          </span>
        )}
      </button>

      {open && (
        <>
          {/* Click outside to close */}
          <div className="fixed inset-0 z-40" onClick={() => setOpen(false)} />

          <div className="fixed left-4 top-16 z-50  w-56 lg:w-72 max-w-[calc(100vw-2rem)] rounded border border-[#DFE1E6] bg-white shadow-lg">
            <div className="flex items-center justify-between border-b px-3 py-2">
              <span className="text-sm font-semibold text-[#172B4D]">
                Notifications
              </span>
              {unread > 0 && (
                <button
                  onClick={markAllRead}
                  className="text-xs text-[#0052CC] hover:underline"
                >
                  Mark all read
                </button>
              )}
            </div>

            <div className="max-h-80 overflow-y-auto">
              {items.length === 0 && (
                <p className="px-3 py-4 text-sm text-[#6B778C]">
                  No notifications yet
                </p>
              )}
              {items.map((n) => (
                <button
                  key={n.id}
                  onClick={() => markRead(n)}
                  className={`block w-full border-b px-3 py-2 text-left text-sm hover:bg-[#F4F5F7] ${
                    n.read
                      ? "text-[#6B778C]"
                      : "bg-[#DEEBFF] font-medium text-[#172B4D]"
                  }`}
                >
                  {n.message}
                  <span className="mt-0.5 block text-[11px] font-normal text-[#6B778C]">
                    {new Date(n.createdAt).toLocaleString()}
                  </span>
                </button>
              ))}
            </div>
          </div>
        </>
      )}
    </div>
  );
};

export default NotificationBell;