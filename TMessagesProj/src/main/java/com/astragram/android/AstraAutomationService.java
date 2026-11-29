package com.astragram.android;

import com.astragram.core.automation.AutomationRule;
import com.astragram.core.automation.MessageContext;
import com.astragram.core.automation.RuleEngine;
import com.astragram.core.config.AstraSettings;
import com.astragram.core.feature.AstraFeature;

import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/**
 * Executes local automation rules when a new message arrives: keyword/regex triggers, cooldowns and
 * auto-replies. Runs on the notification thread and never performs network I/O of its own.
 */
public final class AstraAutomationService implements NotificationCenter.NotificationCenterDelegate {

    private static volatile AstraAutomationService instance;
    private static boolean installed;

    private final RuleEngine.Memory cooldowns = new RuleEngine.Memory();
    private final Map<String, long[]> cache = new HashMap<>();
    private List<AutomationRule> rules = new ArrayList<>();
    private long rulesLoadedAt;

    private AstraAutomationService() {
    }

    public static AstraAutomationService getInstance() {
        AstraAutomationService local = instance;
        if (local == null) {
            synchronized (AstraAutomationService.class) {
                local = instance;
                if (local == null) {
                    instance = local = new AstraAutomationService();
                }
            }
        }
        return local;
    }

    public static void install() {
        if (installed) {
            return;
        }
        installed = true;
        Utilities.globalQueue.postRunnable(() -> {
            try {
                for (int account = 0; account < UserConfig.MAX_ACCOUNT_COUNT; account++) {
                    if (UserConfig.getInstance(account).isClientActivated()) {
                        NotificationCenter.getInstance(account).addObserver(getInstance(),
                                NotificationCenter.didReceiveNewMessages);
                    }
                }
            } catch (Throwable t) {
                FileLog.e(t);
            }
        });
    }

    @Override
    public void didReceivedNotification(int id, int account, Object... args) {
        if (id != NotificationCenter.didReceiveNewMessages || args.length < 2
                || !(args[1] instanceof ArrayList)) {
            return;
        }
        try {
            if (!AstraPreferences.settings().isFeatureEnabled(AstraFeature.AUTO_REPLIES)
                    && !AstraPreferences.settings().isFeatureEnabled(AstraFeature.KEYWORD_TRIGGERS)) {
                return;
            }
            long dialogId = args[0] instanceof Long ? (Long) args[0] : 0L;
            @SuppressWarnings("unchecked")
            ArrayList<TLRPC.Message> messages = (ArrayList<TLRPC.Message>) args[1];
            List<AutomationRule> activeRules = rules();
            for (TLRPC.Message message : messages) {
                if (message == null || message.out || message.message == null
                        || message.message.isEmpty()) {
                    continue;
                }
                if (message.action != null) {
                    continue;
                }
                MessageContext context = new MessageContext(dialogId,
                        MessageObject.getFromChatId(message), message.message,
                        System.currentTimeMillis());
                context.group(dialogId < 0);
                List<RuleEngine.Match> matches = RuleEngine.evaluate(context, activeRules,
                        cooldowns, System.currentTimeMillis(), TimeZone.getDefault());
                for (RuleEngine.Match match : matches) {
                    execute(account, dialogId, match);
                    cooldowns.markFired(match.rule.id, System.currentTimeMillis());
                }
            }
        } catch (Throwable t) {
            FileLog.e(t);
        }
    }

    private void execute(int account, long dialogId, RuleEngine.Match match) {
        if (match.actions.contains(AutomationRule.ACTION_REPLY)
                && match.replyText != null && !match.replyText.isEmpty()) {
            SendMessagesHelper.SendMessageParams params = new SendMessagesHelper.SendMessageParams();
            params.message = match.replyText;
            params.peer = dialogId;
            params.notify = false;
            SendMessagesHelper.getInstance(account).sendMessage(params);
        }
        if (match.actions.contains(AutomationRule.ACTION_ARCHIVE)) {
            MessagesController.getInstance(account).addDialogToFolder(dialogId, 1, 0, 0);
        }
        if (match.actions.contains(AutomationRule.ACTION_MUTE)) {
            // Muting is left to Telegram's own notification settings; the rule is recorded so the
            // UI can explain that no server-side change was made.
            AstraPreferences.settings().record("automation.mute", null, match.rule.name);
        }
    }

    private List<AutomationRule> rules() {
        long now = System.currentTimeMillis();
        if (now - rulesLoadedAt > 5_000L) {
            rules = AutomationRule.listFromJson(AstraPreferences.settings()
                    .getString(AstraSettings.KEY_RULES_JSON, "[]"));
            rulesLoadedAt = now;
        }
        return rules;
    }
}
