"use client";

import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/components/ui/table";
import { useAuth } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";
import { Mail, Trash2, UserPlus } from "lucide-react";
import React, { useEffect, useState } from "react";

const TeamPage = () => {
  const { selectedProject, setSelectedProject } = useAuth();

  const [teamMembers, setTeamMembers] = useState<any[]>([]);
  const [selectedGroup, setSelectedGroup] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  // Load the members of the selected project
  const fetchMembers = async () => {
    if (!selectedProject?.id) return;

    try {
      setLoading(true);
      setError("");
      const res = await axiosInstance.get(`/api/projects/${selectedProject.id}`);
      const members = Array.isArray(res.data?.members) ? res.data.members : [];
      setTeamMembers(members);
    } catch (err) {
      console.error("Failed to load team members", err);
      setTeamMembers([]);
      setError("Could not load team members. Please check that the backend is running.");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchMembers();
  }, [selectedProject?.id]);

  // Create a new user and add it to the selected project
  const handleAddMember = async () => {
    if (!selectedProject) return;

    const name = prompt("Enter member name:");
    if (!name) return;

    const email =
      prompt("Enter member email:") ||
      `${name.toLowerCase().trim().replace(/\s+/g, ".")}@example.com`;

    const group =
      prompt("Enter group (Engineering / Design / Admin):") || "Engineering";

    const password = email.split("@")[0] + "@123";
    const avatar = `https://i.pravatar.cc/150?u=${email}`;

    try {
      setLoading(true);
      setError("");

      const res = await axiosInstance.post("/api/users/signup", {
        name,
        email,
        password,
        role: "MEMBER",
        group,
        avatar,
      });

      const newUser = res.data;
      const updatedMemberIds = Array.from(
        new Set([...(selectedProject.memberIds ?? []), newUser.id])
      );

      await axiosInstance.put(`/api/projects/${selectedProject.id}`, {
        name: selectedProject.name,
        description: selectedProject.description,
        memberIds: updatedMemberIds,
      });

      setSelectedProject({ ...selectedProject, memberIds: updatedMemberIds });
      await fetchMembers();
    } catch (err) {
      console.error("Failed to add member", err);
      setError("Could not add the member. The email may already exist.");
    } finally {
      setLoading(false);
    }
  };

  // Remove a member from the selected project
  const handleDeleteMember = async (userId: string, name: string) => {
    if (!selectedProject) return;
    if (!confirm(`Remove ${name} from project?`)) return;

    try {
      setLoading(true);
      setError("");

      const updatedMemberIds = (selectedProject.memberIds ?? []).filter(
        (id: string) => id !== userId
      );

      await axiosInstance.put(`/api/projects/${selectedProject.id}`, {
        name: selectedProject.name,
        description: selectedProject.description,
        memberIds: updatedMemberIds,
      });

      setSelectedProject({ ...selectedProject, memberIds: updatedMemberIds });
      await fetchMembers();
    } catch (err) {
      console.error("Failed to remove member", err);
      setError("Could not remove the member.");
    } finally {
      setLoading(false);
    }
  };

  // Build the list of groups (a missing group is shown as "No group")
  const groupOf = (member: any): string => member?.group || "No group";

  const groups = Array.from(new Set(teamMembers.map((m) => groupOf(m))));

  const filteredMembers = selectedGroup
    ? teamMembers.filter((m) => groupOf(m) === selectedGroup)
    : teamMembers;

  if (!selectedProject) {
    return (
      <div className="flex h-full items-center justify-center text-sm text-[#6B778C]">
        Select a project to view the team
      </div>
    );
  }

  return (
    <div className="p-8 h-full flex flex-col bg-[#F4F5F7] relative">
      {/* Loader */}
      {loading && (
        <div className="absolute inset-0 bg-white/70 flex items-center justify-center z-50">
          <p className="text-sm text-[#6B778C]">Updating team…</p>
        </div>
      )}

      {/* Header */}
      <header className="mb-6 flex items-center justify-between">
        <div>
          <h1 className="text-3xl font-bold text-[#172B4D]">Team Management</h1>
          <p className="text-[#5E6C84] text-sm mt-1">
            {teamMembers.length} team members
          </p>
        </div>
        <Button
          className="bg-[#0052CC] text-white hover:bg-[#0747A6]"
          onClick={handleAddMember}
        >
          <UserPlus className="mr-2 h-4 w-4" />
          Add Member
        </Button>
      </header>

      {/* Error message */}
      {error && (
        <div className="mb-4 rounded-md bg-red-50 p-3 text-sm text-red-700">
          {error}
        </div>
      )}

      {/* Group Filter */}
      <div className="mb-6 flex flex-wrap gap-2">
        <Button
          variant={selectedGroup === null ? "default" : "outline"}
          onClick={() => setSelectedGroup(null)}
          className={selectedGroup === null ? "bg-[#0052CC] text-white" : ""}
        >
          All Members
        </Button>
        {groups.map((group) => (
          <Button
            key={group}
            variant={selectedGroup === group ? "default" : "outline"}
            onClick={() => setSelectedGroup(group)}
            className={selectedGroup === group ? "bg-[#0052CC] text-white" : ""}
          >
            {group}
          </Button>
        ))}
      </div>

      {/* Table */}
      <div className="flex-1 rounded-lg border bg-white overflow-y-auto">
        <Table>
          <TableHeader className="bg-[#F4F5F7] sticky top-0">
            <TableRow>
              <TableHead>Name</TableHead>
              <TableHead>Email</TableHead>
              <TableHead>Role</TableHead>
              <TableHead>Group</TableHead>
              <TableHead />
            </TableRow>
          </TableHeader>

          <TableBody>
            {filteredMembers.length > 0 ? (
              filteredMembers.map((member: any) => (
                <TableRow key={member.id}>
                  <TableCell>
                    <div className="flex items-center gap-3">
                      <Avatar className="h-8 w-8">
                        <AvatarImage src={member.avatar} />
                        <AvatarFallback>
                          {member.name?.[0] ?? "?"}
                        </AvatarFallback>
                      </Avatar>
                      <span className="font-semibold">
                        {member.name ?? "Unknown"}
                      </span>
                    </div>
                  </TableCell>

                  <TableCell>
                    <div className="flex items-center gap-2">
                      <Mail className="h-4 w-4" />
                      {member.email ?? "-"}
                    </div>
                  </TableCell>

                  <TableCell>
                    <Badge
                      className={
                        member.role === "ADMIN"
                          ? "bg-red-100 text-red-800"
                          : "bg-blue-100 text-blue-800"
                      }
                    >
                      {member.role ?? "MEMBER"}
                    </Badge>
                  </TableCell>

                  <TableCell>
                    <Badge variant="outline" className="bg-[#EBECF0]">
                      {groupOf(member)}
                    </Badge>
                  </TableCell>

                  <TableCell>
                    <Button
                      variant="ghost"
                      size="icon"
                      className="text-red-500"
                      onClick={() =>
                        handleDeleteMember(member.id, member.name ?? "this member")
                      }
                    >
                      <Trash2 className="h-4 w-4" />
                    </Button>
                  </TableCell>
                </TableRow>
              ))
            ) : (
              <TableRow>
                <TableCell colSpan={5} className="text-center py-8">
                  No members found
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </div>
    </div>
  );
};

export default TeamPage;