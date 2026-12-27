package dev.d3sroz.punishment.chat;

/** A private chat for part of the team. */
public enum ChatChannel {
    STAFF("punishment.staffchat", "chat.staff"),
    ADMIN("punishment.adminchat", "chat.admin");

    private final String permission;
    private final String formatKey;

    ChatChannel(String permission, String formatKey) {
        this.permission = permission;
        this.formatKey = formatKey;
    }

    /** Needed both to read and to write. */
    public String permission() {
        return permission;
    }

    /** The line's format in messages.yml. */
    String formatKey() {
        return formatKey;
    }
}
