"use client";

import React, { useEffect, useRef, useState } from "react";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "./ui/dialog";
import { Button } from "./ui/button";
import { MoreHorizontal, Trash2, ExternalLink } from "lucide-react";
import { Avatar, AvatarFallback, AvatarImage } from "./ui/avatar";
import { Textarea } from "./ui/textarea";
import { Badge } from "./ui/badge";
import axiosInstance from "@/lib/Axiosinstance";
import { useAuth } from "@/lib/AuthContext";
import { useIssueRealtime } from "@/lib/useIssueRealtime";
import IssueRelations from "./IssueRelations";
import TimeTracking from "./TimeTracking";
import AttachmentSection from "./AttachmentSection";

const priorityLabels: Record<string, string> = {
  HIGH: "High",
  MEDIUM: "Medium",
  LOW: "Low",
};

const typeIcons: Record<string, string> = {
  BUG: "🐛",
  TASK: "✓",
  STORY: "📖",
};

const IssueModel = ({ issue, isOpen, onClose }: any) => {
  const { user } = useAuth();

  const [assignee, setAssignee] = useState<any>(null);
  const [commentText, setCommentText] = useState("");
  const [loading, setLoading] = useState(false);
  const [localIssue, setLocalIssue] = useState<any>(null);

  // Goes up by one on every change in the project, so the panels below load their data again
  const [refreshKey, setRefreshKey] = useState(0);
  const lastTypingSent = useRef(0);

  const { viewers, typing, sendTyping } = useIssueRealtime(
    isOpen ? issue?.id : undefined,
    issue?.projectId,
    () => setRefreshKey((k) => k + 1)
  );

  useEffect(() => {
    if (!isOpen || !issue?.id) return;

    const fetchIssue = async () => {
      try {
        setLoading(true);
        setLocalIssue(issue);
      } catch (err) {
        console.error("Failed to load issue", err);
      } finally {
        setLoading(false);
      }
    };

    fetchIssue();
  }, [isOpen, issue?.id, issue?.updatedAt]);

  useEffect(() => {
    if (!localIssue?.assigneeId) {
      setAssignee(null);
      return;
    }

    const fetchAssignee = async () => {
      try {
        const res = await axiosInstance.get(
          `/api/users/${localIssue.assigneeId}`,
        );
        setAssignee(res.data);
      } catch (err) {
        console.error("Failed to load assignee", err);
      }
    };

    fetchAssignee();
  }, [localIssue?.assigneeId]);

  const saveComment = async () => {
    if (!commentText.trim() || !user || !localIssue) return;

    try {
      setLoading(true);

      const updatedComments = [
        ...(localIssue.comments || []),
        commentText, // ONLY STRING
      ];

      await axiosInstance.put(`/api/issues/${localIssue.id}`, {
        title: localIssue.title,
        description: localIssue.description,
        type: localIssue.type,
        priority: localIssue.priority,
        status: localIssue.status,
        projectId: localIssue.projectId,
        reporterId: localIssue.reporterId,
        assigneeId: localIssue.assigneeId,
        sprintId: localIssue.sprintId ?? null,
        order: localIssue.order ?? 0,
        comments: updatedComments,
        updatedAt: new Date().toISOString(),
      });

      setLocalIssue((prev: any) => ({
        ...prev,
        comments: updatedComments,
      }));

      setCommentText("");
    } catch (err) {
      console.error("Failed to save comment", err);
    } finally {
      setLoading(false);
    }
  };

  return (
    <Dialog open={isOpen} onOpenChange={onClose}>
      <DialogContent
        aria-describedby={undefined}
        className="max-w-4xl max-h-[90vh] overflow-y-auto"
      >
        <DialogHeader className="p-4 border-b">
          <div className="flex items-center justify-between gap-3 pr-6">
            <DialogTitle className="text-sm font-semibold text-[#5E6C84]">
              {localIssue?.title ?? "Loading issue…"}
            </DialogTitle>
            {viewers.length > 0 && (
              <div className="flex items-center gap-2">
                <span className="text-xs text-[#6B778C]">Also viewing</span>
                <div className="flex -space-x-2">
                  {viewers.slice(0, 4).map((v) => (
                    <Avatar
                      key={v.id}
                      title={v.name}
                      className="h-6 w-6 border-2 border-white"
                    >
                      <AvatarImage src={v.avatar} />
                      <AvatarFallback>{v.name?.[0]}</AvatarFallback>
                    </Avatar>
                  ))}
                </div>
                {viewers.length > 4 && (
                  <span className="text-xs text-[#6B778C]">
                    +{viewers.length - 4}
                  </span>
                )}
              </div>
            )}
          </div>
        </DialogHeader>

        {!localIssue || loading ? (
          <div className="flex h-64 items-center justify-center text-sm text-[#6B778C]">
            Loading issue…
          </div>
        ) : (
          <div className="flex flex-col md:flex-row">
            {/* Main */}
            <div className="flex-1 p-6">
              <h2 className="text-2xl font-semibold mb-4">
                {localIssue.title}
              </h2>

              <IssueRelations
                key={localIssue.id}
                issue={localIssue}
                refreshKey={refreshKey}
              />
              <TimeTracking
                key={`time-${localIssue.id}`}
                issue={localIssue}
                refreshKey={refreshKey}
              />
              <AttachmentSection
                key={`att-${localIssue.id}`}
                issueId={localIssue.id}
                refreshKey={refreshKey}
              />

              <h3 className="text-sm font-semibold mb-2 mt-6">Description</h3>
              <p className="text-sm text-[#42526E] mb-8">
                {localIssue.description || "No description"}
              </p>

              <h3 className="text-sm font-semibold mb-4">
                Comments ({localIssue.comments?.length || 0})
              </h3>

              <div className="space-y-4 mb-6">
                {localIssue.comments?.length > 0 ? (
                  <div className="space-y-3">
                    {localIssue.comments.map(
                      (comment: string, index: number) => (
                        <div
                          key={index}
                          className="rounded-md border border-[#DFE1E6] bg-[#F4F5F7] p-3"
                        >
                          <p className="text-sm text-[#172B4D] whitespace-pre-wrap">
                            {comment}
                          </p>
                        </div>
                      ),
                    )}
                  </div>
                ) : (
                  <p className="text-sm text-[#6B778C] italic">
                    No comments yet
                  </p>
                )}
              </div>

              {/* Add Comment */}
              <div className="flex gap-3">
                <Avatar className="h-8 w-8">
                  <AvatarImage src={user?.avatar} />
                  <AvatarFallback>ME</AvatarFallback>
                </Avatar>
                <div className="flex-1">
                  {typing.length > 0 && (
                    <p className="mb-1 text-xs italic text-[#6B778C]">
                      {typing.map((t) => t.name).join(", ")}{" "}
                      {typing.length === 1 ? "is" : "are"} typing...
                    </p>
                  )}
                  <Textarea
                    placeholder="Add a comment..."
                    value={commentText}
                    onChange={(e) => {
                      setCommentText(e.target.value);
                      // Tell the others at most once every 2 seconds
                      const now = Date.now();
                      if (now - lastTypingSent.current > 2000) {
                        lastTypingSent.current = now;
                        sendTyping();
                      }
                    }}
                  />
                  <div className="flex justify-end mt-2">
                    <Button
                      size="sm"
                      className="bg-[#0052CC] text-white"
                      disabled={!commentText || loading}
                      onClick={saveComment}
                    >
                      Save
                    </Button>
                  </div>
                </div>
              </div>
            </div>

            {/* Sidebar */}
            <div className="w-full md:w-[280px] p-6 border-l">
              <div className="space-y-5">
                <div>
                  <h3 className="text-xs font-bold uppercase mb-1">Status</h3>
                  <Badge>{localIssue.status}</Badge>
                </div>

                <div>
                  <h3 className="text-xs font-bold uppercase mb-1">Type</h3>
                  <span>
                    {typeIcons[localIssue.type]} {localIssue.type}
                  </span>
                </div>

                <div>
                  <h3 className="text-xs font-bold uppercase mb-1">Priority</h3>
                  <Badge>{priorityLabels[localIssue.priority]}</Badge>
                </div>

                <div>
                  <h3 className="text-xs font-bold uppercase mb-1">Assignee</h3>
                  {assignee ? (
                    <div className="flex items-center gap-2">
                      <Avatar className="h-6 w-6">
                        <AvatarImage src={assignee.avatar} />
                        <AvatarFallback>{assignee.name[0]}</AvatarFallback>
                      </Avatar>
                      <span className="text-sm">{assignee.name}</span>
                    </div>
                  ) : (
                    <span className="text-sm italic">Unassigned</span>
                  )}
                </div>
              </div>
            </div>
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
};

export default IssueModel;