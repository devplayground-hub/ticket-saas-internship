"use client";

import React, { useEffect, useRef, useState } from "react";
import { Camera, Mail, Save } from "lucide-react";
import { Avatar, AvatarFallback, AvatarImage } from "@/components/ui/avatar";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/components/ui/card";
import { Input } from "@/components/ui/input";
import { useAuth } from "@/lib/AuthContext";
import axiosInstance from "@/lib/Axiosinstance";

type Message = { type: "ok" | "error"; text: string } | null;

const AVATAR_TYPES = ["image/jpeg", "image/png"];
const AVATAR_MAX_BYTES = 2 * 1024 * 1024;

const getErrorMessage = (err: any) => {
  if (err?.response) {
    return err.response.data?.message || "Something went wrong. Please try again.";
  }
  return "Cannot reach the server. Please try again later.";
};

const MessageBox = ({ message }: { message: Message }) => {
  if (!message) return null;
  const style =
    message.type === "ok"
      ? "border-green-200 bg-green-50 text-green-700"
      : "border-red-200 bg-red-50 text-red-700";
  return (
    <div className={`rounded-md border p-3 text-sm ${style}`}>{message.text}</div>
  );
};

const ProfilePage = () => {
  // Hooks must stay INSIDE the component (only one useAuth call in this file)
  const { user, login, logout } = useAuth();

  const [name, setName] = useState("");
  const [phone, setPhone] = useState("");
  const [profileMessage, setProfileMessage] = useState<Message>(null);
  const [savingProfile, setSavingProfile] = useState(false);

  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [passwordMessage, setPasswordMessage] = useState<Message>(null);
  const [savingPassword, setSavingPassword] = useState(false);

  const [newEmail, setNewEmail] = useState("");
  const [emailPassword, setEmailPassword] = useState("");
  const [emailMessage, setEmailMessage] = useState<Message>(null);
  const [savingEmail, setSavingEmail] = useState(false);

  const fileInputRef = useRef<HTMLInputElement>(null);
  const [avatarMessage, setAvatarMessage] = useState<Message>(null);
  const [uploadingAvatar, setUploadingAvatar] = useState(false);

  const [showDeactivate, setShowDeactivate] = useState(false);
  const [deactivatePassword, setDeactivatePassword] = useState("");
  const [deactivateMessage, setDeactivateMessage] = useState<Message>(null);
  const [deactivating, setDeactivating] = useState(false);

  // Fill the form once the logged-in user is known
  useEffect(() => {
    if (user) {
      setName(user.name ?? "");
      setPhone(user.phone ?? "");
    }
  }, [user?.id]);

  // Result of clicking the confirmation link from the email
  useEffect(() => {
    const result = new URLSearchParams(window.location.search).get("emailChange");
    if (!result) return;
    const texts: Record<string, string> = {
      success: "Your email address was changed",
      expired: "This confirmation link has expired. Please request a new one",
      taken: "This email address is already used by another account",
      invalid: "This confirmation link is not valid or was already used",
    };
    setEmailMessage({
      type: result === "success" ? "ok" : "error",
      text: texts[result] ?? "Unknown result",
    });
    window.history.replaceState(null, "", "/profile");
  }, []);

  // Refresh the saved login with the latest details from the server
  useEffect(() => {
    if (!user?.id) return;
    axiosInstance
      .get(`/api/users/${user.id}`)
      .then((res) => {
        login({
          ...user,
          email: res.data.email,
          name: res.data.name,
          phone: res.data.phone,
          group: res.data.group,
          avatar: res.data.avatar,
          createdAt: res.data.createdAt,
        });
      })
      .catch(() => {});
  }, [user?.id]);

  if (!user) {
    return <div className="p-6">User not found</div>;
  }

  const saveProfile = async () => {
    setSavingProfile(true);
    setProfileMessage(null);
    try {
      const res = await axiosInstance.put(`/api/users/${user.id}`, {
        name,
        phone,
        group: user.group,
      });
      // Keep the saved login (and its token) in sync with the new details
      login({
        ...user,
        name: res.data.name,
        phone: res.data.phone,
        group: res.data.group,
        avatar: res.data.avatar,
      });
      setName(res.data.name);
      setPhone(res.data.phone ?? "");
      setProfileMessage({ type: "ok", text: "Profile updated" });
    } catch (err) {
      setProfileMessage({ type: "error", text: getErrorMessage(err) });
    } finally {
      setSavingProfile(false);
    }
  };

  const changePassword = async () => {
    setPasswordMessage(null);
    if (newPassword !== confirmPassword) {
      setPasswordMessage({ type: "error", text: "New passwords do not match" });
      return;
    }
    setSavingPassword(true);
    try {
      await axiosInstance.put(`/api/users/${user.id}/password`, {
        currentPassword,
        newPassword,
      });
      setCurrentPassword("");
      setNewPassword("");
      setConfirmPassword("");
      setPasswordMessage({ type: "ok", text: "Password changed" });
    } catch (err) {
      setPasswordMessage({ type: "error", text: getErrorMessage(err) });
    } finally {
      setSavingPassword(false);
    }
  };

  const requestEmailChange = async () => {
    setEmailMessage(null);
    setSavingEmail(true);
    try {
      const res = await axiosInstance.post(`/api/users/${user.id}/email-change`, {
        newEmail,
        password: emailPassword,
      });
      setNewEmail("");
      setEmailPassword("");
      setEmailMessage({ type: "ok", text: res.data.message });
    } catch (err) {
      setEmailMessage({ type: "error", text: getErrorMessage(err) });
    } finally {
      setSavingEmail(false);
    }
  };

  const handleAvatarChange = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = ""; // lets the user pick the same file again
    if (!file) return;

    setAvatarMessage(null);
    if (!AVATAR_TYPES.includes(file.type)) {
      setAvatarMessage({ type: "error", text: "Only JPG and PNG images are allowed" });
      return;
    }
    if (file.size > AVATAR_MAX_BYTES) {
      setAvatarMessage({ type: "error", text: "Image must be 2 MB or smaller" });
      return;
    }

    setUploadingAvatar(true);
    try {
      const formData = new FormData();
      formData.append("file", file);
      const res = await axiosInstance.put(`/api/users/${user.id}/avatar`, formData, {
        headers: { "Content-Type": "multipart/form-data" },
      });
      // Keep the saved login in sync so the new photo shows everywhere
      login({ ...user, avatar: res.data.avatar });
      setAvatarMessage({ type: "ok", text: "Profile photo updated" });
    } catch (err) {
      setAvatarMessage({ type: "error", text: getErrorMessage(err) });
    } finally {
      setUploadingAvatar(false);
    }
  };

  const deactivateAccount = async () => {
    setDeactivateMessage(null);
    setDeactivating(true);
    try {
      await axiosInstance.post(`/api/users/${user.id}/deactivate`, {
        password: deactivatePassword,
      });
      logout();
      window.location.href = "/login";
    } catch (err) {
      setDeactivateMessage({ type: "error", text: getErrorMessage(err) });
      setDeactivating(false);
    }
  };

  return (
    <div className="flex h-full flex-col p-6 overflow-auto bg-[#F4F5F7]">
      <div className="mb-8">
        <h1 className="text-3xl font-bold text-[#172B4D] mb-2">Profile Settings</h1>
        <p className="text-[#5E6C84]">
          Manage your personal information and preferences
        </p>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        {/* Profile Card */}
        <Card className="lg:col-span-1">
          <CardHeader>
            <CardTitle className="text-[#172B4D]">About You</CardTitle>
          </CardHeader>
          <CardContent>
            <div className="space-y-4">
              <div className="flex flex-col items-center">
                <Avatar className="h-20 w-20 mb-4">
                  <AvatarImage src={user.avatar || "/placeholder.svg"} />
                  <AvatarFallback>{user.name.charAt(0)}</AvatarFallback>
                </Avatar>
                <h2 className="text-xl font-semibold text-[#172B4D]">{user.name}</h2>
                <Badge className="mt-2">{user.role}</Badge>
                <input
                  ref={fileInputRef}
                  type="file"
                  accept="image/png,image/jpeg"
                  className="hidden"
                  onChange={handleAvatarChange}
                />
                <Button
                  variant="outline"
                  size="sm"
                  className="mt-3"
                  disabled={uploadingAvatar}
                  onClick={() => fileInputRef.current?.click()}
                >
                  <Camera className="h-4 w-4 mr-2" />
                  {uploadingAvatar ? "Uploading..." : "Change Photo"}
                </Button>
                <p className="mt-2 text-xs text-[#5E6C84]">JPG or PNG, up to 2 MB</p>
                <div className="mt-3 w-full">
                  <MessageBox message={avatarMessage} />
                </div>
              </div>

              <div className="space-y-3 pt-4 border-t">
                <div className="flex items-center gap-3 text-sm">
                  <Mail className="h-4 w-4 text-[#5E6C84]" />
                  <span className="text-[#172B4D]">{user.email}</span>
                </div>
                {user.phone && (
                  <div className="flex items-center gap-3 text-sm">
                    <span className="text-[#5E6C84]">Phone:</span>
                    <span className="text-[#172B4D]">{user.phone}</span>
                  </div>
                )}
                <div className="flex items-center gap-3 text-sm">
                  <span className="text-[#5E6C84]">Group:</span>
                  <Badge variant="outline">{user?.group}</Badge>
                </div>
              </div>
            </div>
          </CardContent>
        </Card>

        {/* Settings */}
        <div className="lg:col-span-2 space-y-6">
          {/* Personal Information */}
          <Card>
            <CardHeader>
              <CardTitle className="text-[#172B4D]">Personal Information</CardTitle>
              <CardDescription>Update your contact details</CardDescription>
            </CardHeader>
            <CardContent>
              <div className="space-y-4">
                <MessageBox message={profileMessage} />
                <div>
                  <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                    Full Name
                  </label>
                  <Input
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    className="focus-visible:ring-[#0052CC]"
                  />
                </div>
                <div>
                  <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                    Phone
                  </label>
                  <Input
                    name="phone"
                    type="tel"
                    autoComplete="tel"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                    placeholder="+91 98765 43210"
                    className="focus-visible:ring-[#0052CC]"
                  />
                </div>
                <div>
                  <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                    Email
                  </label>
                  <Input type="email" disabled value={user.email} />
                  <p className="mt-1 text-xs text-[#5E6C84]">
                    To change your email, use the Change Email card below.
                  </p>
                </div>
                <div className="grid grid-cols-2 gap-4">
                  <div>
                    <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                      Role
                    </label>
                    <Input disabled value={user.role} />
                  </div>
                  <div>
                    <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                      Team
                    </label>
                    <Input disabled value={user?.group ?? ""} />
                  </div>
                </div>
                <div className="flex justify-end pt-4">
                  <Button
                    className="bg-[#0052CC] text-white hover:bg-[#0747A6]"
                    disabled={savingProfile}
                    onClick={saveProfile}
                  >
                    <Save className="h-4 w-4 mr-2" />
                    {savingProfile ? "Saving..." : "Save Changes"}
                  </Button>
                </div>
              </div>
            </CardContent>
          </Card>

          {/* Change Password */}
          <Card>
            <CardHeader>
              <CardTitle className="text-[#172B4D]">Change Password</CardTitle>
              <CardDescription>
                At least 8 characters with an uppercase letter, a lowercase letter,
                a number and a special character
              </CardDescription>
            </CardHeader>
            <CardContent>
              <div className="space-y-4">
                <MessageBox message={passwordMessage} />
                <div>
                  <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                    Current Password
                  </label>
                  <Input
                    type="password"
                    autoComplete="current-password"
                    value={currentPassword}
                    onChange={(e) => setCurrentPassword(e.target.value)}
                  />
                </div>
                <div>
                  <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                    New Password
                  </label>
                  <Input
                    type="password"
                    autoComplete="new-password"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                  />
                </div>
                <div>
                  <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                    Confirm New Password
                  </label>
                  <Input
                    type="password"
                    autoComplete="new-password"
                    value={confirmPassword}
                    onChange={(e) => setConfirmPassword(e.target.value)}
                  />
                </div>
                <div className="flex justify-end pt-2">
                  <Button
                    className="bg-[#0052CC] text-white hover:bg-[#0747A6]"
                    disabled={savingPassword}
                    onClick={changePassword}
                  >
                    {savingPassword ? "Saving..." : "Change Password"}
                  </Button>
                </div>
              </div>
            </CardContent>
          </Card>

          {/* Change Email */}
          <Card>
            <CardHeader>
              <CardTitle className="text-[#172B4D]">Change Email</CardTitle>
              <CardDescription>
                We send a confirmation link to the new address. Your email changes
                only after you open it (valid for 30 minutes).
              </CardDescription>
            </CardHeader>
            <CardContent>
              <div className="space-y-4">
                <MessageBox message={emailMessage} />
                <div>
                  <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                    New Email
                  </label>
                  <Input
                    type="email"
                    value={newEmail}
                    onChange={(e) => setNewEmail(e.target.value)}
                  />
                </div>
                <div>
                  <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                    Your Password
                  </label>
                  <Input
                    type="password"
                    autoComplete="current-password"
                    value={emailPassword}
                    onChange={(e) => setEmailPassword(e.target.value)}
                  />
                </div>
                <div className="flex justify-end pt-2">
                  <Button
                    className="bg-[#0052CC] text-white hover:bg-[#0747A6]"
                    disabled={savingEmail}
                    onClick={requestEmailChange}
                  >
                    {savingEmail ? "Sending..." : "Send confirmation link"}
                  </Button>
                </div>
              </div>
            </CardContent>
          </Card>

          {/* Deactivate Account */}
          <Card className="border-red-200">
            <CardHeader>
              <CardTitle className="text-red-700">Deactivate Account</CardTitle>
              <CardDescription>
                You will be logged out and will not be able to log in. Your tickets
                and history are kept.
              </CardDescription>
            </CardHeader>
            <CardContent>
              <div className="space-y-4">
                <MessageBox message={deactivateMessage} />
                {!showDeactivate ? (
                  <div className="flex justify-end">
                    <Button
                      variant="outline"
                      className="border-red-300 text-red-700 hover:bg-red-50"
                      onClick={() => setShowDeactivate(true)}
                    >
                      Deactivate my account
                    </Button>
                  </div>
                ) : (
                  <>
                    <div>
                      <label className="text-sm font-semibold text-[#172B4D] mb-1 block">
                        Enter your password to confirm
                      </label>
                      <Input
                        type="password"
                        autoComplete="current-password"
                        value={deactivatePassword}
                        onChange={(e) => setDeactivatePassword(e.target.value)}
                      />
                    </div>
                    <div className="flex justify-end gap-2">
                      <Button
                        variant="outline"
                        disabled={deactivating}
                        onClick={() => {
                          setShowDeactivate(false);
                          setDeactivatePassword("");
                          setDeactivateMessage(null);
                        }}
                      >
                        Cancel
                      </Button>
                      <Button
                        className="bg-red-600 text-white hover:bg-red-700"
                        disabled={deactivating}
                        onClick={deactivateAccount}
                      >
                        {deactivating ? "Deactivating..." : "Yes, deactivate"}
                      </Button>
                    </div>
                  </>
                )}
              </div>
            </CardContent>
          </Card>

          {/* Activity Information */}
          <Card>
            <CardHeader>
              <CardTitle className="text-[#172B4D]">Activity</CardTitle>
              <CardDescription>Your account activity information</CardDescription>
            </CardHeader>
            <CardContent>
              <div className="flex justify-between text-sm">
                <span className="text-[#5E6C84]">Account Created</span>
                <span className="text-[#172B4D] font-semibold">
                  {user.createdAt
                    ? new Date(user.createdAt).toLocaleDateString()
                    : "-"}
                </span>
              </div>
            </CardContent>
          </Card>
        </div>
      </div>
    </div>
  );
};

export default ProfilePage;