"use client";

import React, { createContext, useContext, useEffect, useState } from "react";
import { isTokenExpired } from "./jwt";

type User = {
  id: string;
  name: string;
  email: string;
  role: string;
  avatar?: string;
  group?: string;
  token?: string;
  createdAt?: any;
  phone?: string;
};

export type Project = {
  id: string;
  name: string;
  key?: string;
  ownerId?: string;
  memberIds?: string[];
  description?: string;
};

type AuthContextType = {
  user: User | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  login: (user: User) => void;
  logout: () => void;
  selectedProject: Project | null;
  setSelectedProject: (project: Project | null) => void;
};

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider = ({ children }: { children: React.ReactNode }) => {
  const [user, setUser] = useState<User | null>(null);
  const [selectedProject, setSelectedProject] = useState<Project | null>(null);
  // True until we have finished reading the saved login from localStorage
  const [isLoading, setIsLoading] = useState(true);

  // Load the saved user and project from localStorage on first load
  useEffect(() => {
     try {
  const storedUser = localStorage.getItem("user");
  if (storedUser) {
    const parsed = JSON.parse(storedUser);
    if (isTokenExpired(parsed?.token)) {
      // Old login: clear it so the user goes to the login page
      localStorage.removeItem("user");
      localStorage.removeItem("selectedProject");
    } else {
      setUser(parsed);
    }
  }
} catch {
  localStorage.removeItem("user");
}

    try {
      const storedProject = localStorage.getItem("selectedProject");
      if (storedProject) {
        setSelectedProject(JSON.parse(storedProject));
      }
    } catch {
      localStorage.removeItem("selectedProject");
    }

    setIsLoading(false);
  }, []);

  const login = (userData: User) => {
    setUser(userData);
    localStorage.setItem("user", JSON.stringify(userData));
  };

  const logout = () => {
    setUser(null);
    setSelectedProject(null);
    localStorage.removeItem("user");
    localStorage.removeItem("selectedProject");
  };

  const handleSelectProject = (project: Project | null) => {
    setSelectedProject(project);
    if (project) {
      localStorage.setItem("selectedProject", JSON.stringify(project));
    } else {
      localStorage.removeItem("selectedProject");
    }
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        isAuthenticated: !!user,
        isLoading,
        login,
        logout,
        selectedProject,
        setSelectedProject: handleSelectProject,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth must be used inside AuthProvider");
  return ctx;
};