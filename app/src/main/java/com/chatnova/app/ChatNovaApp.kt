package com.chatnova.app

import android.app.Application
import com.chatnova.app.data.AdminRepository
import com.chatnova.app.data.AssistantRepository
import com.chatnova.app.data.AuthRepository
import com.chatnova.app.data.ChannelRepository
import com.chatnova.app.data.ChatRepository
import com.chatnova.app.data.FriendRepository
import com.chatnova.app.data.FunZoneRepository
import com.chatnova.app.data.GroupRepository
import com.chatnova.app.data.MediaRepository
import com.chatnova.app.data.PostRepository
import com.chatnova.app.data.Repositories
import com.chatnova.app.data.SocialRepository
import com.chatnova.app.data.StoryRepository
import com.google.firebase.storage.FirebaseStorage
import com.chatnova.app.data.UserRepository
import com.chatnova.app.firebase.FirebaseSetup
import com.chatnova.app.messaging.Notifications
import com.chatnova.app.prefs.OnboardingPrefs
import com.chatnova.app.prefs.ThemePrefs
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions

class ChatNovaApp : Application() {

    /** Null until Firebase is configured (app/google-services.json present). Screens handle null. */
    val repos: Repositories? by lazy {
        if (FirebaseSetup.isConfigured(this)) {
            val db = FirebaseFirestore.getInstance()
            val storage = FirebaseStorage.getInstance()
            val chatRepo = ChatRepository(db)
            val mediaRepo = MediaRepository(storage, chatRepo)
            Repositories(
                auth = AuthRepository(FirebaseAuth.getInstance()),
                users = UserRepository(),
                chats = chatRepo,
                media = mediaRepo,
                friends = FriendRepository(db),
                stories = StoryRepository(db, storage, mediaRepo),
                groups = GroupRepository(db, mediaRepo),
                channels = ChannelRepository(db),
                admin = AdminRepository(db, FirebaseAuth.getInstance()),
                assistant = AssistantRepository(db, FirebaseFunctions.getInstance(), storage, mediaRepo),
                posts = PostRepository(db, storage),
                social = SocialRepository(db),
                funZone = FunZoneRepository(db),
            )
        } else {
            null
        }
    }

    override fun onCreate() {
        super.onCreate()
        ThemePrefs.init(this)
        OnboardingPrefs.init(this)
        Notifications.createChannel(this)
    }
}
