package com.rmagnocopilot.offgridintj.session;

import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.openapi.components.StoragePathMacros;
import com.intellij.openapi.project.Project;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service(Service.Level.PROJECT)
@State(name = "OffGridIntJChatSessions", storages = @Storage(StoragePathMacros.WORKSPACE_FILE))
public final class ChatSessionStore implements PersistentStateComponent<ChatSessionStore.Data> {
    public static final class MessageData {
        public String role = "user";
        public String content = "";
        public String createdAt = Instant.now().toString();

        public MessageData() {}
        public MessageData(String role, String content) {
            this.role = role;
            this.content = content;
            this.createdAt = Instant.now().toString();
        }
    }

    public static final class SessionData {
        public String id = UUID.randomUUID().toString();
        public String title = "Nova conversa";
        public boolean pinned;
        public String createdAt = Instant.now().toString();
        public String updatedAt = Instant.now().toString();
        public List<MessageData> messages = new ArrayList<>();

        @Override public String toString() {
            return (pinned ? "★ " : "") + title;
        }
    }

    public static final class Data {
        public String activeSessionId = "";
        public List<SessionData> sessions = new ArrayList<>();
    }

    private Data data = new Data();

    public ChatSessionStore(Project project) {}

    public static ChatSessionStore getInstance(Project project) {
        return project.getService(ChatSessionStore.class);
    }

    @Override public @Nullable Data getState() { return data; }

    @Override public void loadState(@NotNull Data state) {
        data = state;
        normalize();
    }

    public synchronized SessionData active() {
        normalize();
        return data.sessions.stream().filter(item -> item.id.equals(data.activeSessionId)).findFirst()
                .orElseGet(() -> {
                    SessionData created = create("Nova conversa");
                    data.activeSessionId = created.id;
                    return created;
                });
    }

    public synchronized SessionData create(String title) {
        SessionData session = new SessionData();
        session.title = title == null || title.isBlank() ? "Nova conversa" : title.trim();
        data.sessions.add(session);
        data.activeSessionId = session.id;
        return session;
    }

    public synchronized List<SessionData> list() {
        normalize();
        return data.sessions.stream()
                .sorted(Comparator.comparing((SessionData item) -> !item.pinned)
                        .thenComparing((SessionData item) -> item.updatedAt, Comparator.reverseOrder()))
                .toList();
    }

    public synchronized List<SessionData> search(String query) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isBlank()) return list();
        return list().stream().filter(item -> item.title.toLowerCase(Locale.ROOT).contains(needle)
                || item.messages.stream().anyMatch(message -> message.content != null && message.content.toLowerCase(Locale.ROOT).contains(needle)))
                .toList();
    }

    public synchronized void select(String id) {
        if (data.sessions.stream().anyMatch(item -> item.id.equals(id))) data.activeSessionId = id;
    }

    public synchronized void append(String role, String content) {
        SessionData session = active();
        session.messages.add(new MessageData(role, content));
        session.updatedAt = Instant.now().toString();
        if (session.messages.size() == 1 && "Nova conversa".equals(session.title)) {
            session.title = deriveTitle(content);
        }
        while (session.messages.size() > 80) session.messages.remove(0);
    }

    public synchronized void rename(String id, String title) {
        SessionData session = find(id);
        if (session != null && title != null && !title.isBlank()) {
            session.title = title.trim();
            session.updatedAt = Instant.now().toString();
        }
    }

    public synchronized void togglePin(String id) {
        SessionData session = find(id);
        if (session != null) {
            session.pinned = !session.pinned;
            session.updatedAt = Instant.now().toString();
        }
    }

    public synchronized SessionData duplicate(String id) {
        SessionData original = find(id);
        if (original == null) return active();
        SessionData copy = new SessionData();
        copy.title = original.title + " — cópia";
        copy.pinned = false;
        for (MessageData message : original.messages) copy.messages.add(new MessageData(message.role, message.content));
        data.sessions.add(copy);
        data.activeSessionId = copy.id;
        return copy;
    }

    public synchronized void delete(String id) {
        data.sessions.removeIf(item -> item.id.equals(id));
        if (id.equals(data.activeSessionId)) data.activeSessionId = data.sessions.isEmpty() ? "" : data.sessions.get(0).id;
        normalize();
    }

    public synchronized void clearActive() {
        active().messages.clear();
        active().title = "Nova conversa";
        active().updatedAt = Instant.now().toString();
    }

    private SessionData find(String id) {
        return data.sessions.stream().filter(item -> item.id.equals(id)).findFirst().orElse(null);
    }

    private void normalize() {
        if (data == null) data = new Data();
        if (data.sessions == null) data.sessions = new ArrayList<>();
        for (SessionData session : data.sessions) {
            if (session.id == null || session.id.isBlank()) session.id = UUID.randomUUID().toString();
            if (session.title == null || session.title.isBlank()) session.title = "Nova conversa";
            if (session.messages == null) session.messages = new ArrayList<>();
            if (session.updatedAt == null) session.updatedAt = Instant.now().toString();
        }
        if (data.sessions.isEmpty()) create("Nova conversa");
        if (data.activeSessionId == null || data.sessions.stream().noneMatch(item -> item.id.equals(data.activeSessionId))) {
            data.activeSessionId = data.sessions.get(0).id;
        }
    }

    private static String deriveTitle(String text) {
        if (text == null || text.isBlank()) return "Nova conversa";
        String oneLine = text.replaceAll("\\s+", " ").trim();
        return oneLine.length() <= 48 ? oneLine : oneLine.substring(0, 48) + "…";
    }
}
