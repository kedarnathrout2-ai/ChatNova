package com.chatnova.app.data

/** Created only when Firebase is configured. Screens must handle the case where it is null. */
class Repositories(
    val auth: AuthRepository,
    val users: UserRepository,
    val chats: ChatRepository,
    val friends: FriendRepository,
    val media: MediaRepository,
    val stories: StoryRepository,
    val groups: GroupRepository,
    val channels: ChannelRepository,
    val admin: AdminRepository,
    val assistant: AssistantRepository,
    val posts: PostRepository,
    val social: SocialRepository,
    val funZone: FunZoneRepository,
)
