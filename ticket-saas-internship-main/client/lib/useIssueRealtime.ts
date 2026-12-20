"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { Client } from "@stomp/stompjs";
import { useAuth } from "./AuthContext";
import axiosInstance from "./Axiosinstance";
import type { RealtimeEvent } from "./useProjectRealtime";

const API_URL =  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080";
const WS_URL = API_URL.replace(/^http/, "ws") + "/ws";

// How long "is typing..." stays visible after the last typing message
const TYPING_VISIBLE_MS = 4000;

export type Person = { id: string; name: string; avatar?: string };

// Names and photos are loaded once per user and remembered
const personCache = new Map<string, Person>();

// Live information about the ticket that is open: who is viewing it, who is typing,
// and a callback for every change in its project.
export function useIssueRealtime(
  issueId: string | undefined,
  projectId: string | undefined,
  onProjectEvent: (event: RealtimeEvent) => void
) {
  const { user } = useAuth();
  const token = user?.token;
  const myId = user?.id;

  const [viewerIds, setViewerIds] = useState<string[]>([]);
  const [typingIds, setTypingIds] = useState<string[]>([]);
  const [people, setPeople] = useState<Record<string, Person>>({});

  const clientRef = useRef<Client | null>(null);
  const typingTimers = useRef<Map<string, ReturnType<typeof setTimeout>>>(new Map());

  // Always call the newest onProjectEvent without reconnecting
  const handlerRef = useRef(onProjectEvent);
  useEffect(() => {
    handlerRef.current = onProjectEvent;
  });

  useEffect(() => {
    if (!issueId || !token) return;

    setViewerIds([]);
    setTypingIds([]);

    const timers = typingTimers.current;

    const client = new Client({
      brokerURL: WS_URL,
      // The token goes inside the STOMP CONNECT message, not in the URL
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 5000,
      heartbeatIncoming: 0,
      heartbeatOutgoing: 0,
      onConnect: () => {
        // Who is looking at this ticket (subscribing is what tells the server we are here)
        client.subscribe(`/topic/issues/${issueId}/presence`, (frame) => {
          try {
            const data = JSON.parse(frame.body);
            setViewerIds(Array.isArray(data.viewers) ? data.viewers : []);
          } catch {
            // Ignore a broken message
          }
        });

        // Who is typing a comment right now
        client.subscribe(`/topic/issues/${issueId}/typing`, (frame) => {
          try {
            const { userId } = JSON.parse(frame.body);
            if (!userId) return;

            setTypingIds((ids) => (ids.includes(userId) ? ids : [...ids, userId]));

            const old = timers.get(userId);
            if (old) clearTimeout(old);
            timers.set(
              userId,
              setTimeout(() => {
                timers.delete(userId);
                setTypingIds((ids) => ids.filter((id) => id !== userId));
              }, TYPING_VISIBLE_MS)
            );
          } catch {
            // Ignore a broken message
          }
        });

        // Any change in the project (blockers, time logs, subtasks...) so the panels can reload
        if (projectId) {
          client.subscribe(`/topic/projects/${projectId}`, (frame) => {
            try {
              handlerRef.current(JSON.parse(frame.body));
            } catch {
              // Ignore a broken message
            }
          });
        }
      },
    });

    client.activate();
    clientRef.current = client;

    // Runs when the ticket window closes or another ticket opens
    return () => {
      timers.forEach((t) => clearTimeout(t));
      timers.clear();
      client.deactivate();
      clientRef.current = null;
    };
  }, [issueId, projectId, token]);

  // Load the name and photo of every person we show
  const idsKey = [...viewerIds, ...typingIds].sort().join(",");
  useEffect(() => {
    const wanted = Array.from(new Set([...viewerIds, ...typingIds])).filter(
      (id) => id !== myId
    );
    wanted.forEach(async (id) => {
      if (personCache.has(id)) {
        setPeople((p) => (p[id] ? p : { ...p, [id]: personCache.get(id)! }));
        return;
      }
      try {
        const res = await axiosInstance.get(`/api/users/${id}`);
        const person: Person = {
          id,
          name: res.data.name,
          avatar: res.data.avatar,
        };
        personCache.set(id, person);
        setPeople((p) => ({ ...p, [id]: person }));
      } catch {
        // If the name cannot be loaded, that person is simply not shown
      }
    });
  }, [idsKey, myId]);

  // Tells the others "I am typing". The server decides who the sender is.
  const sendTyping = useCallback(() => {
    const client = clientRef.current;
    if (!client || !client.connected || !issueId) return;
    client.publish({ destination: `/app/issues/${issueId}/typing` });
  }, [issueId]);

  const others = (ids: string[]) =>
    ids.filter((id) => id !== myId && people[id]).map((id) => people[id]);

  return {
    viewers: others(viewerIds),
    typing: others(typingIds),
    sendTyping,
  };
}