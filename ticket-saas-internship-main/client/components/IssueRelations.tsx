"use client";

import React, { useCallback, useEffect, useState } from "react";
import { Trash2, X } from "lucide-react";
import { Button } from "./ui/button";
import { Badge } from "./ui/badge";
import { Input } from "./ui/input";
import axiosInstance from "@/lib/Axiosinstance";

const STATUS_OPTIONS = [
  { id: "TODO", label: "To Do" },
  { id: "IN_PROGRESS", label: "In Progress" },
  { id: "DONE", label: "Done" },
];

const statusLabel: Record<string, string> = {
  TODO: "To Do",
  IN_PROGRESS: "In Progress",
  DONE: "Done",
};

const getErrorMessage = (err: any) => {
  if (err?.response) {
    return err.response.data?.message || "Something went wrong. Please try again.";
  }
  return "Cannot reach the server. Please try again later.";
};

// The server overwrites every field on update, so we always send the full issue
const toUpdateBody = (i: any, status: string) => ({
  title: i.title,
  description: i.description,
  type: i.type,
  priority: i.priority,
  status,
  projectId: i.projectId,
  reporterId: i.reporterId,
  assigneeId: i.assigneeId,
  sprintId: i.sprintId ?? null,
  order: i.order ?? 0,
  comments: i.comments ?? [],
  updatedAt: new Date().toISOString(),
});

 const IssueRelations = ({
  issue,
  onChanged,
  refreshKey = 0,
}: {
  issue: any;
  onChanged?: () => void;
  refreshKey?: number;
}) => {
  const [allIssues, setAllIssues] = useState<any[]>([]);
  const [blockedByIds, setBlockedByIds] = useState<string[]>(
    issue.blockedByIds ?? [],
  );
  const [newSubtask, setNewSubtask] = useState("");
  const [selectedBlocker, setSelectedBlocker] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    if (!issue?.projectId) return;
    try {
      const res = await axiosInstance.get(
        `/api/issues/project/${issue.projectId}`,
      );
      setAllIssues(res.data);
      const fresh = res.data.find((i: any) => i.id === issue.id);
      if (fresh) setBlockedByIds(fresh.blockedByIds ?? []);
    } catch (err) {
      setError(getErrorMessage(err));
    }
  },   [issue?.projectId, issue?.id, refreshKey]);

  useEffect(() => {
    setError("");
    load();
  }, [load]);

  const byId = new Map(allIssues.map((i) => [i.id, i]));
  const isSubtask = !!issue.parentId;
  const parent = isSubtask ? byId.get(issue.parentId) : null;
  const subtasks = allIssues.filter((i) => i.parentId === issue.id);
  const doneCount = subtasks.filter((s) => s.status === "DONE").length;
  const blockers = blockedByIds.map((id) => byId.get(id)).filter(Boolean);
  const blocking = allIssues.filter((i) =>
    (i.blockedByIds ?? []).includes(issue.id),
  );
 
  // Not itself, not already a blocker, and not its own parent or subtask
  const candidates = allIssues.filter(
    (i) =>
      i.id !== issue.id &&
      !blockedByIds.includes(i.id) &&
      i.id !== issue.parentId &&
      i.parentId !== issue.id,
  );

  // Runs an action, shows the server's error message if it fails, then reloads
  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    setError("");
    try {
      await action();
      await load();
      onChanged?.();
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const addSubtask = () => {
    const title = newSubtask.trim();
    if (!title) return;
    run(async () => {
      await axiosInstance.post("/api/issues", {
        title,
        parentId: issue.id,
        type: "TASK",
        priority: issue.priority ?? "MEDIUM",
        status: "TODO",
      });
      setNewSubtask("");
    });
  };

  const changeSubtaskStatus = (sub: any, status: string) =>
    run(async () => {
      await axiosInstance.put(`/api/issues/${sub.id}`, toUpdateBody(sub, status));
    });

  const removeSubtask = (sub: any) => {
    if (!window.confirm(`Delete subtask "${sub.title}"?`)) return;
    run(async () => {
      await axiosInstance.delete(`/api/issues/${sub.id}`);
    });
  };

  const addBlocker = () => {
    if (!selectedBlocker) return;
    run(async () => {
      await axiosInstance.post(
        `/api/issues/${issue.id}/blockers/${selectedBlocker}`,
      );
      setSelectedBlocker("");
    });
  };

  const removeBlocker = (blockerId: string) =>
    run(async () => {
      await axiosInstance.delete(
        `/api/issues/${issue.id}/blockers/${blockerId}`,
      );
    });

  return (
    <div className="mb-8 space-y-6">
      {error && (
        <div className="rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
          {error}
        </div>
      )}

      {isSubtask && (
        <p className="text-sm text-[#42526E]">
          Subtask of:{" "}
          <span className="font-semibold">{parent?.title ?? "…"}</span>
        </p>
      )}

      {/* Subtasks (only for normal issues, a subtask cannot have subtasks) */}
      {!isSubtask && (
        <div>
          <h3 className="text-sm font-semibold mb-2">
            Subtasks ({doneCount}/{subtasks.length})
          </h3>

          {subtasks.length > 0 && (
            <div className="mb-3 h-1.5 w-full rounded bg-[#DFE1E6]">
              <div
                className="h-1.5 rounded bg-[#36B37E]"
                style={{ width: `${(doneCount / subtasks.length) * 100}%` }}
              />
            </div>
          )}

          <div className="space-y-2 mb-3">
            {subtasks.length === 0 && (
              <p className="text-sm text-[#6B778C] italic">No subtasks yet</p>
            )}
            {subtasks.map((s) => (
              <div
                key={s.id}
                className="flex items-center gap-2 rounded-md border border-[#DFE1E6] bg-[#F4F5F7] p-2"
              >
                <span
                  className={`flex-1 text-sm ${
                    s.status === "DONE"
                      ? "line-through text-[#6B778C]"
                      : "text-[#172B4D]"
                  }`}
                >
                  {s.title}
                </span>
                <select
                  value={s.status}
                  disabled={busy}
                  onChange={(e) => changeSubtaskStatus(s, e.target.value)}
                  className="h-8 rounded-md border border-[#DFE1E6] bg-white px-2 text-xs"
                >
                  {STATUS_OPTIONS.map((o) => (
                    <option key={o.id} value={o.id}>
                      {o.label}
                    </option>
                  ))}
                </select>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => removeSubtask(s)}
                  className="text-[#6B778C] hover:text-red-600"
                  aria-label="Delete subtask"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
          </div>

          <div className="flex gap-2">
            <Input
              placeholder="Add a subtask..."
              value={newSubtask}
              onChange={(e) => setNewSubtask(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  addSubtask();
                }
              }}
            />
            <Button
              size="sm"
              className="bg-[#0052CC] text-white"
              disabled={busy || !newSubtask.trim()}
              onClick={addSubtask}
            >
              Add
            </Button>
          </div>
        </div>
      )}

      {/* Blockers */}
      <div>
        <h3 className="text-sm font-semibold mb-2">
          Blocked by ({blockers.length})
        </h3>

        <div className="space-y-2 mb-3">
          {blockers.length === 0 && (
            <p className="text-sm text-[#6B778C] italic">
              Nothing is blocking this issue
            </p>
          )}
          {blockers.map((b: any) => (
            <div
              key={b.id}
              className="flex items-center gap-2 rounded-md border border-[#DFE1E6] bg-[#F4F5F7] p-2"
            >
              <span className="flex-1 text-sm text-[#172B4D]">{b.title}</span>
              <Badge>{statusLabel[b.status] ?? b.status}</Badge>
              <button
                type="button"
                disabled={busy}
                onClick={() => removeBlocker(b.id)}
                className="text-[#6B778C] hover:text-red-600"
                aria-label="Remove blocker"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          ))}
        </div>

        <div className="flex gap-2">
          <select
            value={selectedBlocker}
            onChange={(e) => setSelectedBlocker(e.target.value)}
            className="h-9 flex-1 rounded-md border border-[#DFE1E6] bg-white px-2 text-sm"
          >
            <option value="">Choose a blocking issue...</option>
            {candidates.map((c) => (
              <option key={c.id} value={c.id}>
                {c.title} ({statusLabel[c.status] ?? c.status})
              </option>
            ))}
          </select>
          <Button
            size="sm"
            className="bg-[#0052CC] text-white"
            disabled={busy || !selectedBlocker}
            onClick={addBlocker}
          >
            Add
          </Button>
        </div>

        {blocking.length > 0 && (
          <p className="mt-3 text-xs text-[#5E6C84]">
            This issue is blocking: {blocking.map((b) => b.title).join(", ")}
          </p>
        )}
      </div>
    </div>
  );
};

export default IssueRelations;