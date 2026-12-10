package com.example.jira.model;

import java.time.Instant;

import org.bson.types.ObjectId;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonIgnore;



@Document(collection = "users")
public class User {

    @Id
    private ObjectId id;
    private String name;
    private String email;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;
    private String role;
    private String group;
    private String avatar;
    private String phone;
    private boolean active = true;
        
    // Used for the email change. @JsonIgnore keeps them out of every API response
    @JsonIgnore
    private String pendingEmail;
    @JsonIgnore
    private String emailChangeTokenHash;
    @JsonIgnore
   
    private Instant emailChangeExpiresAt;
    private Instant createdAt = Instant.now();

    public String getId() {
        return id != null ? id.toHexString() : null;
    }

    public ObjectId getObjectId() {
        return id;
    }

    public void setId(ObjectId id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public String getGroup() {
        return group;
    }

    public void setGroup(String group) {
        this.group = group;
    }

    public String getAvatar() {
        return avatar;
    }

    public void setAvatar(String avatar) {
        this.avatar = avatar;
    }

        public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getPendingEmail() { return pendingEmail; }
    public void setPendingEmail(String pendingEmail) { this.pendingEmail = pendingEmail; }

    public String getEmailChangeTokenHash() { return emailChangeTokenHash; }
    public void setEmailChangeTokenHash(String emailChangeTokenHash) { this.emailChangeTokenHash = emailChangeTokenHash; }

    public Instant getEmailChangeExpiresAt() { return emailChangeExpiresAt; }
    public void setEmailChangeExpiresAt(Instant emailChangeExpiresAt) { this.emailChangeExpiresAt = emailChangeExpiresAt; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public Instant getCreatedAt() {
        return createdAt;
    }

}
