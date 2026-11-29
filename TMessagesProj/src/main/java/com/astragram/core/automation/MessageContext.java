package com.astragram.core.automation;

/**
 * Immutable-ish snapshot of one incoming message, everything {@link RuleEngine} needs to decide
 * whether a rule fires. Plain public fields keep it dependency-free and easy to build from the app.
 */
public final class MessageContext {

    public long chatId;
    public long senderId;
    public long nowMillis;
    public String text = "";
    public String chatType = "private";
    public boolean isGroup;
    public boolean isDirect = true;
    public boolean isMention;

    public MessageContext() {
    }

    public MessageContext(long chatId, long senderId, String text, long nowMillis) {
        this.chatId = chatId;
        this.senderId = senderId;
        this.nowMillis = nowMillis;
        this.text = text == null ? "" : text;
    }

    public MessageContext chatType(String type) {
        this.chatType = type == null ? "" : type;
        this.isGroup = "group".equalsIgnoreCase(this.chatType)
                || "supergroup".equalsIgnoreCase(this.chatType);
        this.isDirect = !this.isGroup;
        return this;
    }

    public MessageContext group(boolean group) {
        this.isGroup = group;
        this.isDirect = !group;
        this.chatType = group ? "group" : "private";
        return this;
    }

    public MessageContext mention(boolean mention) {
        this.isMention = mention;
        return this;
    }

    @Override
    public String toString() {
        return "MessageContext{chat=" + chatId + ", sender=" + senderId + ", now=" + nowMillis
                + ", type='" + chatType + "', group=" + isGroup + ", text='"
                + (text.length() > 40 ? text.substring(0, 40) : text) + "'}";
    }
}
