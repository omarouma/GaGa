package app.gagachat.push

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushNotificationPolicyTest {
    @Test fun mutedConversationNeverPostsAMessage() {
        assertFalse(PushNotificationPolicy.shouldPostMessage(isMuted = true, notificationsEnabled = true))
    }

    @Test fun disabledNotificationsNeverPostAMessage() {
        assertFalse(PushNotificationPolicy.shouldPostMessage(isMuted = false, notificationsEnabled = false))
    }

    @Test fun unmutedAndEnabledPostsAMessage() {
        assertTrue(PushNotificationPolicy.shouldPostMessage(isMuted = false, notificationsEnabled = true))
    }
}
