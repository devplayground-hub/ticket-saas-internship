package com.example.jira.controller;

import java.util.Map;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Set;

import javax.imageio.ImageIO;

import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

import com.example.jira.dto.AuthResponse;
import com.example.jira.dto.LoginRequest;
import com.example.jira.dto.SignupRequest;
import com.example.jira.model.User;
import com.example.jira.repository.UserRepository;
import com.example.jira.security.JwtUtil;
import com.example.jira.service.EmailService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/users")
public class Usercontroller {

    public record ProfileRequest(String name, String phone, String group, String avatar) {
    }

    public record PasswordRequest(String currentPassword, String newPassword) {
    }

    public record EmailChangeRequest(String newEmail, String password) {
    }

    private static final Logger log = LoggerFactory.getLogger(Usercontroller.class);
    private static final String EMAIL_PATTERN = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$";
    private static final long MAX_AVATAR_BYTES = 2L * 1024 * 1024;
    private static final int AVATAR_SIZE = 256;
    private static final Set<String> ALLOWED_AVATAR_TYPES = Set.of("image/jpeg", "image/png");

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private EmailService emailService;

    @Value("${app.backend-url:http://localhost:8080}")
    private String backendUrl;

    @Value("${app.frontend-url:http://localhost:3000}")
    private String frontendUrl;

    private ObjectId parseId(String id) {
        try {
            return new ObjectId(id);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid user id");
        }
    }

    private User findUser(String id) {
        return userRepository.findById(parseId(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    // A user may only change their own account (the caller comes from the JWT)
    private void requireSelf(String id, String callerId) {
        if (!id.equals(callerId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only change your own account");
        }
    }

    private AuthResponse toAuthResponse(User user) {
        String token = jwtUtil.generateToken(user.getId(), user.getEmail(), user.getRole());
        return new AuthResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getGroup(),
                user.getAvatar(),
                user.getPhone(),
                user.getCreatedAt(),
                token);
    }

    // Phone is optional. Spaces, dashes and brackets are removed, 7 to 15 digits, "+" allowed in front
    private String cleanPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String cleaned = phone.replaceAll("[\\s\\-()]", "");
        if (!cleaned.matches("^\\+?[0-9]{7,15}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Phone number must have 7 to 15 digits (a leading + is allowed)");
        }
        return cleaned;
    }

    private void checkStrongPassword(String pw) {
        if (pw == null || pw.length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password must be at least 8 characters");
        }
        if (pw.length() > 64) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password can be at most 64 characters");
        }
        if (pw.chars().anyMatch(Character::isWhitespace)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password must not contain spaces");
        }
        if (pw.chars().noneMatch(Character::isUpperCase)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password needs at least one uppercase letter");
        }
        if (pw.chars().noneMatch(Character::isLowerCase)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password needs at least one lowercase letter");
        }
        if (pw.chars().noneMatch(Character::isDigit)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password needs at least one number");
        }
        if (pw.chars().allMatch(Character::isLetterOrDigit)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password needs at least one special character");
        }
    }

    private static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // SIGNUP
    @PostMapping("/signup")
    public AuthResponse signup(@Valid @RequestBody SignupRequest req) {
        String email = req.email().trim().toLowerCase();

        if (userRepository.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }

        // Nobody can make themselves ADMIN through signup
        String role = (req.role() == null || req.role().equalsIgnoreCase("ADMIN"))
                ? "USER"
                : req.role();

        User user = new User();
        user.setName(req.name().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(req.password()));
        user.setRole(role);
        user.setGroup(req.group());
        user.setAvatar(req.avatar());

        return toAuthResponse(userRepository.save(user));
    }

    // LOGIN
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        User user = userRepository.findByEmail(req.email().trim().toLowerCase())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!passwordEncoder.matches(req.password(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        return toAuthResponse(user);
    }

    // GET USER BY ID
    @GetMapping("/{id}")
    public User getUserById(@PathVariable String id) {
        return findUser(id);
    }

    // EDIT PROFILE (only your own; email and role cannot be changed here)
    @PutMapping("/{id}")
    public User editProfile(@PathVariable String id,
                            @RequestBody ProfileRequest req,
                            @RequestAttribute("userId") String callerId) {
        requireSelf(id, callerId);
        User user = findUser(id);

        if (req.name() == null || req.name().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
        }
        String name = req.name().trim();
        if (name.length() < 2 || name.length() > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Name must be 2 to 50 characters");
        }

        user.setName(name);
        user.setPhone(cleanPhone(req.phone()));

        if (req.group() != null) {
            String group = req.group().trim();
            if (group.length() > 50) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Group can be at most 50 characters");
            }
            user.setGroup(group);
        }

        if (req.avatar() != null) {
            if (req.avatar().length() > 500) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Avatar link is too long");
            }
            user.setAvatar(req.avatar());
        }

        return userRepository.save(user);
    }

    // CHANGE PASSWORD (needs the current password and a strong new one)
    @PutMapping("/{id}/password")
    public Map<String, String> changePassword(@PathVariable String id,
                                              @RequestBody PasswordRequest req,
                                              @RequestAttribute("userId") String callerId) {
        requireSelf(id, callerId);
        User user = findUser(id);

        if (req.currentPassword() == null || req.currentPassword().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is required");
        }

            // DEACTIVATE ACCOUNT (only your own; needs the password; all data is kept)
    @PostMapping("/{id}/deactivate")
    public Map<String, String> deactivateAccount(@PathVariable String id,
                                                 @RequestBody DeactivateRequest req,
                                                 @RequestAttribute("userId") String callerId) {
        requireSelf(id, callerId);
        User user = findUser(id);

        if (req.password() == null || req.password().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is required");
        }
        // 400 and not 401, because the app logs the user out on every 401
        if (!passwordEncoder.matches(req.password(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is incorrect");
        }

        user.setActive(false);
        userRepository.save(user);
        return Map.of("message", "Account deactivated");
    } 

        // 400 and not 401, because the app logs the user out on every 401
        if (!passwordEncoder.matches(req.currentPassword(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
        }

        checkStrongPassword(req.newPassword());

        if (req.newPassword().equals(req.currentPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "New password must be different from the current password");
        }

        user.setPassword(passwordEncoder.encode(req.newPassword()));
        userRepository.save(user);
        return Map.of("message", "Password changed");
    }

    // UPLOAD PROFILE PHOTO (only your own; JPG or PNG up to 2 MB)
    @PutMapping(value = "/{id}/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, String> uploadAvatar(@PathVariable String id,
                                            @RequestParam("file") MultipartFile file,
                                            @RequestAttribute("userId") String callerId) {
        requireSelf(id, callerId);
        User user = findUser(id);

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Please choose an image");
        }
        if (file.getSize() > MAX_AVATAR_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Image must be 2 MB or smaller");
        }
        if (!ALLOWED_AVATAR_TYPES.contains(file.getContentType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Only JPG and PNG images are allowed");
        }

        // Really decode the file: a fake image (for example an .exe renamed to .png) returns null here
        BufferedImage source;
        try {
            source = ImageIO.read(file.getInputStream());
        } catch (IOException e) {
            source = null;
        }
        if (source == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This file is not a valid image");
        }

        // Cut the biggest centered square, then shrink it to 256 x 256
        int side = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - side) / 2;
        int y = (source.getHeight() - side) / 2;
        BufferedImage square = source.getSubimage(x, y, side, side);

        BufferedImage small = new BufferedImage(AVATAR_SIZE, AVATAR_SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = small.createGraphics();
        g.setColor(Color.WHITE); // transparent PNG parts become white
        g.fillRect(0, 0, AVATAR_SIZE, AVATAR_SIZE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(square, 0, 0, AVATAR_SIZE, AVATAR_SIZE, null);
        g.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(small, "jpg", out);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not process the image");
        }

        String dataUrl = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        user.setAvatar(dataUrl);
        userRepository.save(user);

        return Map.of("avatar", dataUrl);
    }

    // REQUEST AN EMAIL CHANGE: a confirmation link is sent to the new address
    @PostMapping("/{id}/email-change")
    public Map<String, String> requestEmailChange(@PathVariable String id,
                                                  @RequestBody EmailChangeRequest req,
                                                  @RequestAttribute("userId") String callerId) {
        public record DeactivateRequest(String password) {
    }
        requireSelf(id, callerId);
        User user = findUser(id);

        if (req.password() == null || req.password().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is required");
        }
        // 400 and not 401, because the app logs the user out on every 401
        if (!passwordEncoder.matches(req.password(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is incorrect");
        }

        if (req.newEmail() == null || req.newEmail().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "New email is required");
        }
        String newEmail = req.newEmail().trim().toLowerCase();
        if (!newEmail.matches(EMAIL_PATTERN)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is not valid");
        }
        if (newEmail.equals(user.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This is already your email");
        }
        if (userRepository.findByEmail(newEmail).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already exists");
        }

        // A random one-time token. Only its hash is saved, the link carries the real token
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        user.setPendingEmail(newEmail);
        user.setEmailChangeTokenHash(sha256(token));
        user.setEmailChangeExpiresAt(Instant.now().plusSeconds(30 * 60));
        userRepository.save(user);

        String link = backendUrl + "/api/users/confirm-email?token=" + token;
        try {
            emailService.send(newEmail, "Confirm your new email address",
                    "Hi " + user.getName() + ",\n\n"
                            + "Open this link within 30 minutes to confirm your new email address:\n"
                            + link + "\n\n"
                            + "If you did not ask for this, you can ignore this email.");
        } catch (RuntimeException e) {
            log.error("Could not send the email change link", e);
            user.setPendingEmail(null);
            user.setEmailChangeTokenHash(null);
            user.setEmailChangeExpiresAt(null);
            userRepository.save(user);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Could not send the email. Please try again later");
        }

        return Map.of("message", "We sent a confirmation link to " + newEmail
                + ". It is valid for 30 minutes");
    }

    // CONFIRM AN EMAIL CHANGE (the link from the email, works without login)
    @GetMapping("/confirm-email")
    public ResponseEntity<Void> confirmEmail(@RequestParam String token) {
        String result = "invalid";

        User user = userRepository.findByEmailChangeTokenHash(sha256(token)).orElse(null);
        if (user != null) {
            if (user.getEmailChangeExpiresAt() == null
                    || user.getEmailChangeExpiresAt().isBefore(Instant.now())) {
                result = "expired";
            } else if (userRepository.findByEmail(user.getPendingEmail()).isPresent()) {
                result = "taken";
            } else {
                user.setEmail(user.getPendingEmail());
                result = "success";
            }

            // The link works only once
            user.setPendingEmail(null);
            user.setEmailChangeTokenHash(null);
            user.setEmailChangeExpiresAt(null);
            userRepository.save(user);
        }

                if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is deactivated");
        }

        return ResponseEntity.status(HttpStatus.FOUND)
                .header("Location", frontendUrl + "/profile?emailChange=" + result)
                .build();
    }
}