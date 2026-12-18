"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import axiosInstance from "@/lib/Axiosinstance";
import { useAuth } from "@/lib/AuthContext";

type Attachment = {
  id: string;
  fileName: string;
  contentType: string;
  size: number;
  uploadedBy: string;
  createdAt: string;
};

const formatSize = (bytes: number) =>
  bytes < 1024 * 1024
    ? `${(bytes / 1024).toFixed(1)} KB`
    : `${(bytes / (1024 * 1024)).toFixed(1)} MB`;

const AttachmentSection = ({ issueId }: { issueId: string }) => {
  const { user } = useAuth();
  const [items, setItems] = useState<Attachment[]>([]);
  const [error, setError] = useState("");
  const [uploading, setUploading] = useState(false);
  const inputRef = useRef<HTMLInputElement>(null);

  const load = useCallback(async () => {
    try {
      const res = await axiosInstance.get(`/api/issues/${issueId}/attachments`);
      setItems(Array.isArray(res.data) ? res.data : []);
    } catch (err) {
      console.error("Attachments load failed", err);
    }
  }, [issueId]);

  useEffect(() => {
    load();
  }, [load]);

  const handleUpload = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;

    setError("");
    if (file.size > 5 * 1024 * 1024) {
      setError("File is larger than 5 MB");
      e.target.value = "";
      return;
    }

    const form = new FormData();
    form.append("file", file);

    try {
      setUploading(true);
      await axiosInstance.post(`/api/issues/${issueId}/attachments`, form, {
        headers: { "Content-Type": "multipart/form-data" },
      });
      await load();
    } catch (err: any) {
      setError(err?.response?.data?.message || "Upload failed");
    } finally {
      setUploading(false);
      if (inputRef.current) inputRef.current.value = "";
    }
  };

  const handleDownload = async (a: Attachment) => {
    try {
      const res = await axiosInstance.get(
        `/api/issues/${issueId}/attachments/${a.id}/download`,
        { responseType: "blob" }
      );
      const url = URL.createObjectURL(res.data);
      const link = document.createElement("a");
      link.href = url;
      link.download = a.fileName;
      link.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError("Download failed");
    }
  };

  const handleDelete = async (a: Attachment) => {
    if (!window.confirm(`Delete "${a.fileName}"?`)) return;
    try {
      await axiosInstance.delete(`/api/issues/${issueId}/attachments/${a.id}`);
      await load();
    } catch (err: any) {
      setError(err?.response?.data?.message || "Delete failed");
    }
  };

  const AttachmentSection = ({
  issueId,
  refreshKey = 0,
}: {
  issueId: string;
  refreshKey?: number;
}) => {

  return (
    <div className="mt-6">
      <h3 className="mb-2 text-base font-semibold text-[#172B4D]">
        Attachments ({items.length})
      </h3>

      {items.length === 0 && (
        <p className="mb-2 text-sm italic text-[#6B778C]">No attachments yet</p>
      )}

      <ul className="mb-3 space-y-1">
        {items.map((a) => (
          <li
            key={a.id}
            className="flex items-center justify-between rounded border border-[#DFE1E6] px-3 py-2 text-sm"
          >
            <button
              onClick={() => handleDownload(a)}
              className="truncate text-left text-[#0052CC] hover:underline"
            >
              {a.fileName}
              <span className="ml-2 text-xs text-[#6B778C]">{formatSize(a.size)}</span>
            </button>
            {a.uploadedBy === user?.id && (
              <button
                onClick={() => handleDelete(a)}
                className="ml-3 text-xs text-red-600 hover:underline"
              >
                Delete
              </button>
            )}
          </li>
        ))}
      </ul>

      <input
        ref={inputRef}
        type="file"
        accept=".png,.jpg,.jpeg,.gif,.pdf,.txt"
        onChange={handleUpload}
        disabled={uploading}
        className="text-sm"
      />
      {uploading && <p className="mt-1 text-xs text-[#6B778C]">Uploading...</p>}
      {error && <p className="mt-1 text-sm text-red-600">{error}</p>}
      <p className="mt-1 text-xs text-[#6B778C]">PNG, JPG, GIF, PDF or TXT, up to 5 MB</p>
    </div>
  );
};

export default AttachmentSection;