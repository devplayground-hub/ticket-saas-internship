"use client";

import { ChevronRight } from "lucide-react";
import { useAuth } from "@/lib/AuthContext";

// Shows: Projects > <selected project name> > <current page>
const ProjectBreadcrumb = ({ page }: { page: string }) => {
  const { selectedProject } = useAuth();

  return (
    <div className="flex items-center gap-2 text-sm text-[#5E6C84]">
      <span>Projects</span>
      <ChevronRight className="h-4 w-4" />
      <span>{selectedProject?.name ?? "Select a project"}</span>
      <ChevronRight className="h-4 w-4" />
      <span>{page}</span>
    </div>
  );
};

export default ProjectBreadcrumb;