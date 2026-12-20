"use client";

import { useEffect, useRef } from "react";
import { Client } from "@stomp/stompjs";
import { useAuth } from "./AuthContext";

// What the server sends. Only ids are sent, never ticket data.
export type RealtimeEvent = {
  type: "CREATED" | "UPDATED" | "DELETED" | "SYNC";
  projectId: string;
  issueId: string;
  actorId: string;
};

const API_URL =  process.env.NEXT_PUBLIC_API_BASE_URL || "http://localhost:8080";
// http://... becomes ws://... and https://... becomes wss://...
const WS_URL = API_URL.replace(/^http/, "ws") + "/ws";

// Listens to live changes of one project. Calls onEvent for every change.
export function useProjectRealtime(
  projectId: string | undefined,
  onEvent: (event: RealtimeEvent) => void
) {
  const { user } = useAuth();
  const token = user?.token;

  // Always call the newest onEvent without reconnecting
  const handlerRef = useRef(onEvent);
  useEffect(() => {
    handlerRef.current = onEvent;
  });

  useEffect(() => {
    if (!projectId || !token) return;

    let connectedBefore = false;

    const client = new Client({
      brokerURL: WS_URL,
      // The token goes inside the STOMP CONNECT message, not in the URL
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 5000,
      heartbeatIncoming: 0,
      heartbeatOutgoing: 0,
      onConnect: () => {
        client.subscribe(`/topic/projects/${projectId}`, (frame) => {
          try {
            handlerRef.current(JSON.parse(frame.body));
          } catch {
            // Ignore a broken message
          }
        });

        // After a reconnect some events may have been missed, so ask for a full refresh
        if (connectedBefore) {
          handlerRef.current({
            type: "SYNC",
            projectId,
            issueId: "",
            actorId: "",
          });
        }
        connectedBefore = true;
      },
    });

    client.activate();

    // Runs when the page is closed or the project changes
    return () => {
      client.deactivate();
    };
  }, [projectId, token]);
}