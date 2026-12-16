package edu.stusystem.service.common.ai;

import edu.stusystem.common.CurrentUser;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/** Stable fingerprint of the data-scope inputs that authorized a stored AI answer. */
public final class AiScopeFingerprint {
    private AiScopeFingerprint() { }

    public static String of(CurrentUser user, List<String> scopeKeys) {
        if (user == null) return null;
        List<String> keys = scopeKeys == null ? List.of() : scopeKeys.stream().sorted().toList();
        String material = "ID:" + user.id()
                + "\nROLE:" + (user.role() == null ? "" : user.role())
                + "\nSTUDENT:" + (user.studentId() == null ? "" : user.studentId())
                + "\nKEYS:" + String.join("\n", keys);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(material.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
