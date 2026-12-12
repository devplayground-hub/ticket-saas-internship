"use client";

import React, { useCallback, useEffect, useState } from "react";
import { Pencil, Trash2 } from "lucide-react";
import { Button } from "./ui/button";
import { Input } from "./ui/input";
import { Textarea } from "./ui/textarea";
import axiosInstance from "@/lib/Axiosinstance";
import { useAuth } from "@/lib/AuthContext";

// Today as yyyy-mm-dd in local time
const todayString = () => new Date().toLocaleDateString("en-CA");

const getErrorMessage = (err: any) => {
  if (err?.response) {
    return err.response.data?.message || "Something went wrong. Please try again.";
  }
  return "Cannot reach the server. Please try again later.";
};

const actionLabels: Record<string, string> = {
  WORKLOG_UPDATED: "Edited",
  WORKLOG_DELETED: "Deleted",
};

const TimeTracking = ({
  issue,
  refreshKey = 0,
}: {
  issue: any;
  refreshKey?: number;
}) => {

  const { user, selectedProject } = useAuth();

  const [logs, setLogs] = useState<any[]>([]);
  const [totalHours, setTotalHours] = useState(0);
  const [sprintTotal, setSprintTotal] = useState<number | null>(null);
  const [audit, setAudit] = useState<any[]>([]);
  const [showAudit, setShowAudit] = useState(false);

  const [logDate, setLogDate] = useState(todayString());
  const [hours, setHours] = useState("");
  const [description, setDescription] = useState("");
  const [editingId, setEditingId] = useState<string | null>(null);

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  // Only the assignee or the project manager (owner) can edit or delete entries
  const canModify =
    !!user?.id &&
    (user.id === issue.assigneeId || user.id === selectedProject?.ownerId);

  const load = useCallback(async () => {
    if (!issue?.id) return;
    try {
      const res = await axiosInstance.get(`/api/issues/${issue.id}/worklogs`);
      setLogs(res.data.logs ?? []);
      setTotalHours(res.data.totalHours ?? 0);
    } catch (err) {
      setError(getErrorMessage(err));
    }

    if (issue.sprintId) {
      try {
        const res = await axiosInstance.get(`/api/sprints/${issue.sprintId}/worklogs`);
        setSprintTotal(res.data.totalHours ?? 0);
      } catch {
        setSprintTotal(null);
      }
    } else {
      setSprintTotal(null);
    }
  }, [issue?.id, issue?.sprintId, refreshKey]);
  const loadAudit = useCallback(async () => {
    if (!issue?.id) return;
    try {
      const res = await axiosInstance.get(`/api/issues/${issue.id}/worklogs/audit`);
      setAudit(res.data);
    } catch (err) {
      setError(getErrorMessage(err));
    }
  }, [issue?.id]);

  useEffect(() => {
    setError("");
    load();
  }, [load]);

  useEffect(() => {
    if (showAudit) loadAudit();
  }, [showAudit, loadAudit]);

  // Runs an action, shows the server's error message if it fails, then reloads
  const run = async (action: () => Promise<void>) => {
    setBusy(true);
    setError("");
    try {
      await action();
      await load();
      if (showAudit) await loadAudit();
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const resetForm = () => {
    setEditingId(null);
    setLogDate(todayString());
    setHours("");
    setDescription("");
  };

  const submit = () => {
    const body = {
      logDate,
      hours: hours === "" ? null : Number(hours),
      description,
    };

    if (editingId) {
      if (!window.confirm("Save the changes to this time entry?")) return;
      run(async () => {
        await axiosInstance.put(`/api/worklogs/${editingId}?confirm=true`, body);
        resetForm();
      });
    } else {
      run(async () => {
        await axiosInstance.post(`/api/issues/${issue.id}/worklogs`, body);
        resetForm();
      });
    }
  };

  const startEdit = (log: any) => {
    setError("");
    setEditingId(log.id);
    setLogDate(log.logDate);
    setHours(String(log.hours));
    setDescription(log.description);
  };

  const removeLog = (log: any) => {
    if (!window.confirm("Delete this time entry? This cannot be undone.")) return;
    run(async () => {
      await axiosInstance.delete(`/api/worklogs/${log.id}?confirm=true`);
      if (editingId === log.id) resetForm();
    });
  };

  return (
    <div className="mb-8">
      <div className="mb-2 flex flex-wrap items-center gap-x-4">
        <h3 className="text-sm font-semibold">Time tracking</h3>
        <span className="text-sm text-[#42526E]">
          Total: <b>{totalHours} h</b>
        </span>
        {sprintTotal !== null && (
          <span className="text-sm text-[#42526E]">
            Sprint total: <b>{sprintTotal} h</b>
          </span>
        )}
      </div>

      {error && (
        <div className="mb-3 rounded-md border border-red-200 bg-red-50 p-3 text-sm text-red-700">
          {error}
        </div>
      )}

      <div className="mb-3 space-y-2">
        {logs.length === 0 && (
          <p className="text-sm text-[#6B778C] italic">No time logged yet</p>
        )}
        {logs.map((l) => (
          <div
            key={l.id}
            className="flex items-start gap-2 rounded-md border border-[#DFE1E6] bg-[#F4F5F7] p-2"
          >
            <div className="min-w-0 flex-1">
              <p className="break-words text-sm text-[#172B4D]">{l.description}</p>
              <p className="text-xs text-[#6B778C]">
                {l.logDate} · {l.hours} h{l.userId === user?.id ? " · you" : ""}
              </p>
            </div>
            {canModify && (
              <>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => startEdit(l)}
                  className="text-[#6B778C] hover:text-[#0052CC]"
                  aria-label="Edit time entry"
                >
                  <Pencil className="h-4 w-4" />
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => removeLog(l)}
                  className="text-[#6B778C] hover:text-red-600"
                  aria-label="Delete time entry"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </>
            )}
          </div>
        ))}
      </div>

      <div className="space-y-2 rounded-md border border-[#DFE1E6] p-3">
        <p className="text-xs font-semibold text-[#42526E]">
          {editingId ? "Edit time entry" : "Log time"}
        </p>
        <div className="flex gap-2">
          <Input
            type="date"
            value={logDate}
            onChange={(e) => setLogDate(e.target.value)}
          />
          <Input
            type="number"
            step="0.25"
            min="0"
            placeholder="Hours"
            value={hours}
            onChange={(e) => setHours(e.target.value)}
          />
        </div>
        <Textarea
          rows={2}
          placeholder="What did you work on?"
          value={description}
          onChange={(e) => setDescription(e.target.value)}
        />
        <div className="flex gap-2">
          <Button
            size="sm"
            className="bg-[#0052CC] text-white"
            disabled={busy}
            onClick={submit}
          >
            {editingId ? "Save changes" : "Log time"}
          </Button>
          {editingId && (
            <button
              type="button"
              onClick={resetForm}
              className="rounded-md border border-[#DFE1E6] bg-white px-3 text-sm text-[#172B4D]"
            >
              Cancel
            </button>
          )}
        </div>
      </div>

      <button
        type="button"
        onClick={() => setShowAudit((v) => !v)}
        className="mt-3 text-xs font-semibold text-[#0052CC]"
      >
        {showAudit ? "Hide history" : "Show history of changes"}
      </button>

      {showAudit && (
        <div className="mt-2 space-y-2">
          {audit.length === 0 && (
            <p className="text-sm text-[#6B778C] italic">No edits or deletes yet</p>
          )}
          {audit.map((a) => (
            <div
              key={a.id}
              className="rounded-md border border-[#DFE1E6] bg-white p-2 text-xs text-[#42526E]"
            >
              <p>
                <b>{actionLabels[a.action] ?? a.action}</b> ·{" "}
                {new Date(a.createdAt).toLocaleString()} ·{" "}
                {a.userId === user?.id ? "you" : "another user"}
              </p>
              <p>Before: {a.before}</p>
              {a.after && <p>After: {a.after}</p>}
            </div>
          ))}
        </div>
      )}
    </div>
  );
};

export default TimeTracking;