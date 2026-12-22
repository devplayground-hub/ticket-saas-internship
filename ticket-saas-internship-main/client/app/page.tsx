const handleAddMember = async () => {
  if (!selectedProject) return;

  const email = prompt("Enter member email:")?.trim();
  if (!email) return;

  try {
    setLoading(true);
    setError("");

    // 1) Pehle dekho ki is email ka account pehle se hai ya nahi
    try {
      const res = await axiosInstance.post(
        `/api/projects/${selectedProject.id}/members`,
        { email }
      );
      setSelectedProject({ ...selectedProject, memberIds: res.data.memberIds });
      await fetchMembers();
      return;
    } catch (err: any) {
      if (err?.response?.status !== 404) throw err;
    }

    // 2) Account nahi mila: naya account banao (purana tarika)
    const name = prompt("No account with this email. Enter a name to create one:");
    if (!name) return;
    const group =
      prompt("Enter group (Engineering / Design / Admin):") || "Engineering";

    const password = email.split("@")[0] + "@123";
    const avatar = `https://i.pravatar.cc/150?u=${email}`;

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
  } catch (err: any) {
    console.error("Failed to add member", err);
    setError(err?.response?.data?.message || "Could not add the member.");
  } finally {
    setLoading(false);
  }
};