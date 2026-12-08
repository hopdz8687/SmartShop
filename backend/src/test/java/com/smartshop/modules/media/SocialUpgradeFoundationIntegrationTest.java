package com.smartshop.modules.media;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.service.MediaValidationService;
import com.smartshop.modules.media.service.MediaValidationService.ValidatedMediaUpload;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentReaction;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import com.smartshop.modules.social.repository.SocialCommentReactionRepository;
import com.smartshop.modules.social.repository.SocialCommentRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.social.service.SocialPostService;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.entity.VideoComment;
import com.smartshop.modules.video.entity.VideoCommentLike;
import com.smartshop.modules.video.repository.VideoCommentLikeRepository;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import com.smartshop.modules.video.service.VideoInteractionService;
import com.smartshop.modules.video.service.VideoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

@SpringBootTest
class SocialUpgradeFoundationIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @MockitoSpyBean
    private SocialPostRepository socialPostRepository;

    @Autowired
    private SocialPostService socialPostService;

    @Autowired
    private SocialCommentRepository socialCommentRepository;

    @Autowired
    private SocialCommentReactionRepository socialCommentReactionRepository;

    @Autowired
    private VideoRepository videoRepository;

    @MockitoSpyBean
    private VideoCommentRepository videoCommentRepository;

    @Autowired
    private VideoCommentLikeRepository videoCommentLikeRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private MediaValidationService mediaValidationService;

    @Autowired
    private MediaLinkService mediaLinkService;

    @Autowired
    private VideoService videoService;

    @Autowired
    private VideoInteractionService videoInteractionService;

    private User author;
    private User otherUser;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        author = userRepository.save(User.builder()
            .email("suf-author-" + suffix + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Author " + suffix)
            .status(UserStatus.ACTIVE)
            .build());

        otherUser = userRepository.save(User.builder()
            .email("suf-other-" + suffix + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Other " + suffix)
            .status(UserStatus.ACTIVE)
            .build());
    }

    @Test
    void socialCommentReactionEnforcesUniquePerCommentAndUser() {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Post for comment reaction")
            .status(SocialPostStatus.PUBLISHED)
            .build());

        SocialComment comment = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .authorUser(author)
            .content("Root comment")
            .depth(0)
            .status(SocialCommentStatus.VISIBLE)
            .build());

        socialCommentReactionRepository.saveAndFlush(SocialCommentReaction.builder()
            .comment(comment)
            .user(otherUser)
            .reactionType(SocialReactionType.LOVE)
            .build());

        assertThat(socialCommentReactionRepository.findByCommentIdAndUserId(comment.getId(), otherUser.getId()))
            .isPresent()
            .get()
            .extracting(SocialCommentReaction::getReactionType)
            .isEqualTo(SocialReactionType.LOVE);

        assertThatThrownBy(() -> socialCommentReactionRepository.saveAndFlush(SocialCommentReaction.builder()
            .comment(comment)
            .user(otherUser)
            .reactionType(SocialReactionType.HAHA)
            .build()))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void videoCommentSupportsSingleLevelReplyAndUniqueLikes() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video for comment upgrade")
            .build());

        VideoComment root = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .content("Root video comment")
            .build());
        assertThat(root.getParentCommentId()).isNull();
        assertThat(root.getDepth()).isZero();

        VideoComment reply = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .parentCommentId(root.getId())
            .depth(1)
            .content("Direct reply")
            .build());
        assertThat(reply.getParentCommentId()).isEqualTo(root.getId());
        assertThat(reply.getDepth()).isEqualTo(1);

        assertThatThrownBy(() -> videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .parentCommentId(reply.getId())
            .depth(2)
            .content("Invalid nested reply")
            .build()))
            .isInstanceOf(DataIntegrityViolationException.class);

        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder()
            .comment(root)
            .user(otherUser)
            .build());

        assertThat(videoCommentLikeRepository.existsByCommentIdAndUserId(root.getId(), otherUser.getId())).isTrue();
        assertThat(videoCommentLikeRepository.countByCommentId(root.getId())).isEqualTo(1L);

        assertThatThrownBy(() -> videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder()
            .comment(root)
            .user(otherUser)
            .build()))
            .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void mediaValidationSupportsImageAndVideoForCommentPurposesAsPublic() {
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        byte[] mp4Bytes = new byte[]{0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0x00};

        ValidatedMediaUpload socialImg = mediaValidationService.validateForUpload(
            new MockMultipartFile("file", "comment.jpg", "image/jpeg", jpegBytes),
            MediaPurpose.SOCIAL_COMMENT
        );
        assertThat(socialImg.visibility()).isEqualTo(MediaVisibility.PUBLIC);
        assertThat(socialImg.mediaType()).isEqualTo(MediaType.IMAGE);

        ValidatedMediaUpload videoVid = mediaValidationService.validateForUpload(
            new MockMultipartFile("file", "reply.mp4", "video/mp4", mp4Bytes),
            MediaPurpose.VIDEO_COMMENT
        );
        assertThat(videoVid.visibility()).isEqualTo(MediaVisibility.PUBLIC);
        assertThat(videoVid.mediaType()).isEqualTo(MediaType.VIDEO);
    }

    @Test
    void commentMediaAllowsAtMostOneImageOrVideoAndUsesOutboxOnDetach() {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Post with comment media")
            .status(SocialPostStatus.PUBLISHED)
            .build());

        SocialComment socialComment = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .authorUser(author)
            .content("Comment with 1 image")
            .depth(0)
            .status(SocialCommentStatus.VISIBLE)
            .build());

        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video with comment media")
            .build());

        VideoComment videoComment = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .content("Video comment with 1 video")
            .build());

        MediaFile socialImage = createPendingAttachMedia(author, MediaPurpose.SOCIAL_COMMENT, MediaType.IMAGE, "image/jpeg");
        MediaFile socialImage2 = createPendingAttachMedia(author, MediaPurpose.SOCIAL_COMMENT, MediaType.IMAGE, "image/png");
        MediaFile socialVideo = createPendingAttachMedia(author, MediaPurpose.SOCIAL_COMMENT, MediaType.VIDEO, "video/mp4");
        MediaFile socialVideo2 = createPendingAttachMedia(author, MediaPurpose.SOCIAL_COMMENT, MediaType.VIDEO, "video/webm");
        MediaFile postImage = createPendingAttachMedia(author, MediaPurpose.SOCIAL_POST, MediaType.IMAGE, "image/jpeg");

        // Cannot attach 2 images simultaneously to SOCIAL_COMMENT
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            socialComment.getId(),
            List.of(new MediaAttachItem(socialImage.getId(), 0), new MediaAttachItem(socialImage2.getId(), 1))
        )).isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("MEDIA_ATTACHMENT_LIMIT_EXCEEDED");

        // Cannot attach mismatched purpose
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            socialComment.getId(),
            List.of(new MediaAttachItem(postImage.getId(), 0))
        )).isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("MEDIA_PURPOSE_ENTITY_MISMATCH");

        // Cannot attach as non-owner
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            otherUser.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            socialComment.getId(),
            List.of(new MediaAttachItem(socialImage.getId(), 0))
        )).isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("ACCESS_DENIED");

        // Attach 1 image + 1 video to SOCIAL_COMMENT succeeds
        List<MediaLink> links = mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            socialComment.getId(),
            List.of(new MediaAttachItem(socialImage.getId(), 0), new MediaAttachItem(socialVideo.getId(), 1))
        );
        assertThat(links).hasSize(2);
        assertThat(mediaFileRepository.findById(socialImage.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaFileRepository.findById(socialVideo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);

        // Cannot attach a second video when 1 image + 1 video are already attached
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            socialComment.getId(),
            List.of(new MediaAttachItem(socialVideo2.getId(), 0))
        )).isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("MEDIA_ATTACHMENT_LIMIT_EXCEEDED");

        // Detach enqueues outbox delete
        mediaLinkService.detachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            socialComment.getId(),
            List.of(socialImage.getId(), socialVideo.getId())
        );
        assertThat(mediaLinkRepository.existsByMediaId(socialImage.getId())).isFalse();
        assertThat(mediaFileRepository.findById(socialImage.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(socialImage.getId()))
            .isPresent()
            .get()
            .extracting(o -> o.getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);

        // Attach 1 video to VIDEO_COMMENT succeeds
        MediaFile vcVideo = createPendingAttachMedia(author, MediaPurpose.VIDEO_COMMENT, MediaType.VIDEO, "video/mp4");
        List<MediaLink> vcLinks = mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.VIDEO_COMMENT,
            videoComment.getId(),
            List.of(new MediaAttachItem(vcVideo.getId(), 0))
        );
        assertThat(vcLinks).hasSize(1);
        assertThat(mediaFileRepository.findById(vcVideo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
    }

    @Test
    void deleteVideoDeletesUnlikedCommentsAndLikedCommentTreesWithMediaCleanup() {
        // 1. Video with unliked comment
        Video videoWithUnlikedComment = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video with unliked comment")
            .build());
        VideoComment unlikedComment = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(videoWithUnlikedComment)
            .user(otherUser)
            .content("Unliked comment")
            .build());

        videoService.deleteVideo(author.getId(), videoWithUnlikedComment.getId());

        assertThat(videoRepository.findById(videoWithUnlikedComment.getId())).isEmpty();
        assertThat(videoCommentRepository.findById(unlikedComment.getId())).isEmpty();

        // 2. Video with attached media, multiple comments (root + reply), and comment likes
        Video videoWithLikedComments = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video with liked comments")
            .build());
        MediaFile attachedVideoMedia = createPendingAttachMedia(
            author,
            MediaPurpose.VIDEO_SHOPPING,
            MediaType.VIDEO,
            "video/mp4"
        );
        mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.VIDEO,
            videoWithLikedComments.getId(),
            List.of(new MediaAttachItem(attachedVideoMedia.getId(), 0))
        );

        VideoComment root1 = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(videoWithLikedComments)
            .user(author)
            .content("Root comment 1")
            .build());
        VideoComment reply1 = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(videoWithLikedComments)
            .user(otherUser)
            .parentCommentId(root1.getId())
            .depth(1)
            .content("Reply to root 1")
            .build());
        VideoComment root2 = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(videoWithLikedComments)
            .user(otherUser)
            .content("Root comment 2")
            .build());

        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder()
            .comment(root1)
            .user(otherUser)
            .build());
        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder()
            .comment(reply1)
            .user(author)
            .build());
        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder()
            .comment(root2)
            .user(author)
            .build());

        videoService.deleteVideo(author.getId(), videoWithLikedComments.getId());

        assertThat(videoRepository.findById(videoWithLikedComments.getId())).isEmpty();
        assertThat(videoCommentRepository.countByVideoId(videoWithLikedComments.getId())).isZero();
        assertThat(videoCommentLikeRepository.countByCommentId(root1.getId())).isZero();
        assertThat(videoCommentLikeRepository.countByCommentId(reply1.getId())).isZero();
        assertThat(videoCommentLikeRepository.countByCommentId(root2.getId())).isZero();
        assertThat(mediaLinkRepository.existsByMediaId(attachedVideoMedia.getId())).isFalse();
        assertThat(mediaFileRepository.findById(attachedVideoMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(attachedVideoMedia.getId()))
            .isPresent()
            .get()
            .extracting(o -> o.getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);
    }

    @Test
    void deleteSingleVideoCommentDeletesCommentLikesFirst() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video for single comment delete")
            .build());

        VideoComment comment = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .content("Liked single comment")
            .build());

        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder()
            .comment(comment)
            .user(author)
            .build());

        videoInteractionService.deleteComment(otherUser.getId(), video.getId(), comment.getId());

        assertThat(videoCommentLikeRepository.countByCommentId(comment.getId())).isZero();
        assertThat(videoCommentRepository.findById(comment.getId())).isEmpty();
        assertThat(videoRepository.findById(video.getId())).isPresent();
    }

    @Test
    void deleteSingleVideoCommentWithMediaDetachesMediaAndEnqueuesOutbox() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video for single comment media delete")
            .build());

        VideoComment comment = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .content("Comment with image")
            .build());

        MediaFile commentMedia = createPendingAttachMedia(
            otherUser,
            MediaPurpose.VIDEO_COMMENT,
            MediaType.IMAGE,
            "image/jpeg"
        );
        mediaLinkService.attachMedia(
            otherUser.getId(),
            MediaEntityType.VIDEO_COMMENT,
            comment.getId(),
            List.of(new MediaAttachItem(commentMedia.getId(), 0))
        );

        videoInteractionService.deleteComment(otherUser.getId(), video.getId(), comment.getId());

        assertThat(videoCommentRepository.findById(comment.getId())).isEmpty();
        assertThat(mediaLinkRepository.existsByMediaId(commentMedia.getId())).isFalse();
        assertThat(mediaFileRepository.findById(commentMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(commentMedia.getId()))
            .isPresent()
            .get()
            .extracting(o -> o.getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);
    }

    @Test
    void deleteVideoCleansUpMultiAuthorCommentMediaAndPreservesOtherReferencesAndSnapshotProtected() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video with multi-author comment media")
            .build());

        Video otherVideo = videoRepository.saveAndFlush(Video.builder()
            .user(otherUser)
            .caption("Other video sharing reference")
            .build());

        VideoComment rootByAuthor = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .content("Author root comment")
            .build());
        VideoComment replyByOther = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .parentCommentId(rootByAuthor.getId())
            .depth(1)
            .content("Other user reply with media")
            .build());
        VideoComment rootByOther = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .content("Other user root with snapshotProtected media")
            .build());
        VideoComment otherVideoComment = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(otherVideo)
            .user(otherUser)
            .content("Comment on other video")
            .build());

        // 1. Reply media by otherUser (no other links) -> PENDING_DELETE + outbox
        MediaFile replyMedia = createPendingAttachMedia(
            otherUser,
            MediaPurpose.VIDEO_COMMENT,
            MediaType.VIDEO,
            "video/mp4"
        );
        mediaLinkService.attachMedia(
            otherUser.getId(),
            MediaEntityType.VIDEO_COMMENT,
            replyByOther.getId(),
            List.of(new MediaAttachItem(replyMedia.getId(), 0))
        );

        // 2. Snapshot-protected media on rootByOther -> RETAINED, no outbox
        MediaFile protectedMedia = createPendingAttachMedia(
            otherUser,
            MediaPurpose.VIDEO_COMMENT,
            MediaType.IMAGE,
            "image/jpeg"
        );
        protectedMedia.setSnapshotProtected(true);
        protectedMedia = mediaFileRepository.saveAndFlush(protectedMedia);
        mediaLinkService.attachMedia(
            otherUser.getId(),
            MediaEntityType.VIDEO_COMMENT,
            rootByOther.getId(),
            List.of(new MediaAttachItem(protectedMedia.getId(), 0))
        );

        // 3. Media on rootByAuthor that also has another valid MediaLink -> stays ATTACHED, no outbox
        MediaFile sharedMedia = createPendingAttachMedia(
            author,
            MediaPurpose.VIDEO_COMMENT,
            MediaType.IMAGE,
            "image/jpeg"
        );
        mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.VIDEO_COMMENT,
            rootByAuthor.getId(),
            List.of(new MediaAttachItem(sharedMedia.getId(), 0))
        );
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(sharedMedia)
            .entityType(MediaEntityType.VIDEO_COMMENT)
            .entityId(otherVideoComment.getId())
            .displayOrder(0)
            .build());

        videoService.deleteVideo(author.getId(), video.getId());

        assertThat(videoRepository.findById(video.getId())).isEmpty();
        assertThat(videoCommentRepository.countByVideoId(video.getId())).isZero();

        // Reply media by non-video-owner cleaned up
        assertThat(mediaLinkRepository.existsByMediaId(replyMedia.getId())).isFalse();
        assertThat(mediaFileRepository.findById(replyMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(replyMedia.getId()))
            .isPresent()
            .get()
            .extracting(o -> o.getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);

        // Snapshot-protected media retained
        assertThat(mediaLinkRepository.existsByMediaId(protectedMedia.getId())).isFalse();
        assertThat(mediaFileRepository.findById(protectedMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.findByMediaId(protectedMedia.getId())).isEmpty();

        // Shared media with another valid link stays ATTACHED
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.VIDEO_COMMENT,
            rootByAuthor.getId()
        )).isEmpty();
        assertThat(mediaLinkRepository.existsByMediaId(sharedMedia.getId())).isTrue();
        assertThat(mediaFileRepository.findById(sharedMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.findByMediaId(sharedMedia.getId())).isEmpty();
    }

    @Test
    void deleteVideoRollsBackCommentMediaCleanupWhenDeletionFails() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video for rollback test")
            .build());

        VideoComment comment = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .content("Comment with media before failure")
            .build());

        MediaFile commentMedia = createPendingAttachMedia(
            otherUser,
            MediaPurpose.VIDEO_COMMENT,
            MediaType.IMAGE,
            "image/jpeg"
        );
        mediaLinkService.attachMedia(
            otherUser.getId(),
            MediaEntityType.VIDEO_COMMENT,
            comment.getId(),
            List.of(new MediaAttachItem(commentMedia.getId(), 0))
        );

        doThrow(new DataAccessResourceFailureException("Simulated failure deleting comments"))
            .when(videoCommentRepository)
            .deleteByVideoId(video.getId());

        try {
            assertThatThrownBy(() -> videoService.deleteVideo(author.getId(), video.getId()))
                .isInstanceOf(DataAccessResourceFailureException.class);
        } finally {
            reset(videoCommentRepository);
        }

        assertThat(videoRepository.findById(video.getId())).isPresent();
        assertThat(videoCommentRepository.findById(comment.getId())).isPresent();
        assertThat(mediaLinkRepository.existsByMediaId(commentMedia.getId())).isTrue();
        assertThat(mediaFileRepository.findById(commentMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.findByMediaId(commentMedia.getId())).isEmpty();
    }

    @Test
    void deleteRootVideoCommentDeletesRepliesFromOtherUsersLikesAndMediaWhilePreservingSharedAndProtected() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video for root comment tree delete")
            .build());
        Video otherVideo = videoRepository.saveAndFlush(Video.builder()
            .user(otherUser)
            .caption("Other video holding shared media link")
            .build());

        VideoComment root = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .content("Root comment")
            .build());
        VideoComment reply1 = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .parentCommentId(root.getId())
            .depth(1)
            .content("Reply 1 by other user")
            .build());
        VideoComment reply2 = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .parentCommentId(root.getId())
            .depth(1)
            .content("Reply 2 by root author")
            .build());
        VideoComment unrelatedRoot = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .content("Unrelated root comment")
            .build());
        VideoComment otherVideoComment = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(otherVideo)
            .user(otherUser)
            .content("Comment on other video")
            .build());

        // Likes on root and replies
        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder().comment(root).user(otherUser).build());
        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder().comment(reply1).user(author).build());
        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder().comment(reply2).user(otherUser).build());

        // Root media -> shared with otherVideoComment (stays ATTACHED)
        MediaFile sharedRootMedia = createPendingAttachMedia(author, MediaPurpose.VIDEO_COMMENT, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(author.getId(), MediaEntityType.VIDEO_COMMENT, root.getId(),
            List.of(new MediaAttachItem(sharedRootMedia.getId(), 0)));
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(sharedRootMedia)
            .entityType(MediaEntityType.VIDEO_COMMENT)
            .entityId(otherVideoComment.getId())
            .displayOrder(0)
            .build());

        // Reply 1 media by otherUser -> PENDING_DELETE + outbox
        MediaFile reply1Media = createPendingAttachMedia(otherUser, MediaPurpose.VIDEO_COMMENT, MediaType.VIDEO, "video/mp4");
        mediaLinkService.attachMedia(otherUser.getId(), MediaEntityType.VIDEO_COMMENT, reply1.getId(),
            List.of(new MediaAttachItem(reply1Media.getId(), 0)));

        // Reply 2 media snapshotProtected -> RETAINED, no outbox
        MediaFile reply2Protected = createPendingAttachMedia(author, MediaPurpose.VIDEO_COMMENT, MediaType.IMAGE, "image/jpeg");
        reply2Protected.setSnapshotProtected(true);
        reply2Protected = mediaFileRepository.saveAndFlush(reply2Protected);
        mediaLinkService.attachMedia(author.getId(), MediaEntityType.VIDEO_COMMENT, reply2.getId(),
            List.of(new MediaAttachItem(reply2Protected.getId(), 0)));

        // Non-author cannot delete root
        assertThatThrownBy(() -> videoInteractionService.deleteComment(otherUser.getId(), video.getId(), root.getId()))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("ACCESS_DENIED");

        // Root author deletes root -> deletes root + both replies + likes + media
        videoInteractionService.deleteComment(author.getId(), video.getId(), root.getId());

        assertThat(videoCommentRepository.findById(root.getId())).isEmpty();
        assertThat(videoCommentRepository.findById(reply1.getId())).isEmpty();
        assertThat(videoCommentRepository.findById(reply2.getId())).isEmpty();
        assertThat(videoCommentRepository.findById(unrelatedRoot.getId())).isPresent();
        assertThat(videoCommentLikeRepository.countByCommentId(root.getId())).isZero();
        assertThat(videoCommentLikeRepository.countByCommentId(reply1.getId())).isZero();
        assertThat(videoCommentLikeRepository.countByCommentId(reply2.getId())).isZero();

        // Reply 1 media -> PENDING_DELETE + outbox
        assertThat(mediaLinkRepository.existsByMediaId(reply1Media.getId())).isFalse();
        assertThat(mediaFileRepository.findById(reply1Media.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(reply1Media.getId()))
            .isPresent()
            .get()
            .extracting(o -> o.getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);

        // Reply 2 snapshotProtected -> RETAINED
        assertThat(mediaLinkRepository.existsByMediaId(reply2Protected.getId())).isFalse();
        assertThat(mediaFileRepository.findById(reply2Protected.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.findByMediaId(reply2Protected.getId())).isEmpty();

        // Shared root media -> still ATTACHED via otherVideoComment
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.VIDEO_COMMENT, root.getId())).isEmpty();
        assertThat(mediaLinkRepository.existsByMediaId(sharedRootMedia.getId())).isTrue();
        assertThat(mediaFileRepository.findById(sharedRootMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.findByMediaId(sharedRootMedia.getId())).isEmpty();
    }

    @Test
    void deleteSingleVideoReplyDoesNotAffectRootOrSiblingAndRejectsNonAuthor() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video for single reply delete")
            .build());

        VideoComment root = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .content("Root comment")
            .build());
        VideoComment replyToDelete = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .parentCommentId(root.getId())
            .depth(1)
            .content("Reply to delete")
            .build());
        VideoComment siblingReply = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .parentCommentId(root.getId())
            .depth(1)
            .content("Sibling reply")
            .build());

        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder().comment(replyToDelete).user(author).build());
        MediaFile replyMedia = createPendingAttachMedia(otherUser, MediaPurpose.VIDEO_COMMENT, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(otherUser.getId(), MediaEntityType.VIDEO_COMMENT, replyToDelete.getId(),
            List.of(new MediaAttachItem(replyMedia.getId(), 0)));

        // Video owner (non-author of reply) cannot delete otherUser's reply
        assertThatThrownBy(() -> videoInteractionService.deleteComment(author.getId(), video.getId(), replyToDelete.getId()))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getErrorCode())
            .isEqualTo("ACCESS_DENIED");

        // Reply author deletes only that reply
        videoInteractionService.deleteComment(otherUser.getId(), video.getId(), replyToDelete.getId());

        assertThat(videoCommentRepository.findById(replyToDelete.getId())).isEmpty();
        assertThat(videoCommentRepository.findById(root.getId())).isPresent();
        assertThat(videoCommentRepository.findById(siblingReply.getId())).isPresent();
        assertThat(videoCommentLikeRepository.countByCommentId(replyToDelete.getId())).isZero();
        assertThat(mediaFileRepository.findById(replyMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
    }

    @Test
    void deleteRootVideoCommentRollsBackOnFailure() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(author)
            .caption("Video for tree delete rollback")
            .build());

        VideoComment root = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .content("Root comment")
            .build());
        VideoComment reply = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(otherUser)
            .parentCommentId(root.getId())
            .depth(1)
            .content("Reply comment")
            .build());

        MediaFile replyMedia = createPendingAttachMedia(otherUser, MediaPurpose.VIDEO_COMMENT, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(otherUser.getId(), MediaEntityType.VIDEO_COMMENT, reply.getId(),
            List.of(new MediaAttachItem(replyMedia.getId(), 0)));

        doThrow(new DataAccessResourceFailureException("Simulated failure deleting replies"))
            .when(videoCommentRepository)
            .deleteByIdIn(List.of(reply.getId()));

        try {
            assertThatThrownBy(() -> videoInteractionService.deleteComment(author.getId(), video.getId(), root.getId()))
                .isInstanceOf(DataAccessResourceFailureException.class);
        } finally {
            reset(videoCommentRepository);
        }

        assertThat(videoCommentRepository.findById(root.getId())).isPresent();
        assertThat(videoCommentRepository.findById(reply.getId())).isPresent();
        assertThat(mediaLinkRepository.existsByMediaId(replyMedia.getId())).isTrue();
        assertThat(mediaFileRepository.findById(replyMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.findByMediaId(replyMedia.getId())).isEmpty();
    }

    @Test
    void deletePostRollsBackMediaDetachWhenStatusUpdateFails() {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Post for rollback test")
            .status(SocialPostStatus.PUBLISHED)
            .build());

        MediaFile postMedia = createPendingAttachMedia(
            author,
            MediaPurpose.SOCIAL_POST,
            MediaType.IMAGE,
            "image/jpeg"
        );
        mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_POST,
            post.getId(),
            List.of(new MediaAttachItem(postMedia.getId(), 0))
        );

        doThrow(new DataAccessResourceFailureException("Simulated failure saving deleted post"))
            .when(socialPostRepository)
            .saveAndFlush(any(SocialPost.class));

        try {
            assertThatThrownBy(() -> socialPostService.deletePost(author.getId(), post.getId()))
                .isInstanceOf(DataAccessResourceFailureException.class);
        } finally {
            reset(socialPostRepository);
        }

        SocialPost persisted = socialPostRepository.findById(post.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(SocialPostStatus.PUBLISHED);
        assertThat(persisted.getDeletedAt()).isNull();
        assertThat(mediaLinkRepository.existsByMediaId(postMedia.getId())).isTrue();
        assertThat(mediaFileRepository.findById(postMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.findByMediaId(postMedia.getId())).isEmpty();

        // Clean up test post so public feed tests without mocked StorageProvider do not hydrate it
        socialPostService.deletePost(author.getId(), post.getId());
    }

    @Test
    void deletePostCascadesPostAndNestedCommentMediaAcrossAuthorsWhilePreservingCommentsAndProtectedMedia() {
        User thirdUser = userRepository.save(User.builder()
            .email("suf-third-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Third Commenter")
            .status(UserStatus.ACTIVE)
            .build());

        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Post with multi-author nested comment media")
            .status(SocialPostStatus.PUBLISHED)
            .build());
        SocialPost otherPost = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(otherUser)
            .content("Other active post")
            .status(SocialPostStatus.PUBLISHED)
            .build());

        MediaFile postMedia = createPendingAttachMedia(author, MediaPurpose.SOCIAL_POST, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_POST,
            post.getId(),
            List.of(new MediaAttachItem(postMedia.getId(), 0))
        );

        SocialComment rootWithMedia = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .authorUser(otherUser)
            .depth(0)
            .content("Root comment with media")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        MediaFile rootMedia = createPendingAttachMedia(otherUser, MediaPurpose.SOCIAL_COMMENT, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(
            otherUser.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            rootWithMedia.getId(),
            List.of(new MediaAttachItem(rootMedia.getId(), 0))
        );

        SocialComment replyLevel1 = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(rootWithMedia.getId())
            .parentCommentId(rootWithMedia.getId())
            .authorUser(author)
            .depth(1)
            .content("Reply level 1 with video")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        MediaFile replyMedia = createPendingAttachMedia(author, MediaPurpose.SOCIAL_COMMENT, MediaType.VIDEO, "video/mp4");
        mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            replyLevel1.getId(),
            List.of(new MediaAttachItem(replyMedia.getId(), 0))
        );

        SocialComment replyLevel2 = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(rootWithMedia.getId())
            .parentCommentId(replyLevel1.getId())
            .authorUser(thirdUser)
            .depth(2)
            .content("Reply level 2 with snapshot-protected media")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        MediaFile protectedReplyMedia = createPendingAttachMedia(thirdUser, MediaPurpose.SOCIAL_COMMENT, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(
            thirdUser.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            replyLevel2.getId(),
            List.of(new MediaAttachItem(protectedReplyMedia.getId(), 0))
        );
        protectedReplyMedia.setSnapshotProtected(true);
        mediaFileRepository.saveAndFlush(protectedReplyMedia);

        SocialComment commentWithoutMedia = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .authorUser(otherUser)
            .depth(0)
            .content("Plain text comment")
            .status(SocialCommentStatus.VISIBLE)
            .build());

        SocialComment sharedCommentOnDeletedPost = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .authorUser(otherUser)
            .depth(0)
            .content("Comment with shared media")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        SocialComment sharedCommentOnOtherPost = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(otherPost)
            .authorUser(otherUser)
            .depth(0)
            .content("Other post comment sharing same media")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        MediaFile sharedMedia = createPendingAttachMedia(otherUser, MediaPurpose.SOCIAL_COMMENT, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(
            otherUser.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            sharedCommentOnDeletedPost.getId(),
            List.of(new MediaAttachItem(sharedMedia.getId(), 0))
        );
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(sharedMedia)
            .entityType(MediaEntityType.SOCIAL_COMMENT)
            .entityId(sharedCommentOnOtherPost.getId())
            .displayOrder(0)
            .build());

        socialPostService.deletePost(author.getId(), post.getId());

        SocialPost deletedPost = socialPostRepository.findById(post.getId()).orElseThrow();
        assertThat(deletedPost.getStatus()).isEqualTo(SocialPostStatus.DELETED);
        assertThat(deletedPost.getDeletedAt()).isNotNull();

        // Comments are preserved (not hard-deleted)
        assertThat(socialCommentRepository.findById(rootWithMedia.getId())).isPresent();
        assertThat(socialCommentRepository.findById(replyLevel1.getId())).isPresent();
        assertThat(socialCommentRepository.findById(replyLevel2.getId())).isPresent();
        assertThat(socialCommentRepository.findById(commentWithoutMedia.getId())).isPresent();

        // Post, root comment, and nested reply media are detached and queued to outbox
        for (MediaFile expectedQueued : List.of(postMedia, rootMedia, replyMedia)) {
            assertThat(mediaLinkRepository.existsByMediaId(expectedQueued.getId())).isFalse();
            assertThat(mediaFileRepository.findById(expectedQueued.getId()).orElseThrow().getStatus())
                .isEqualTo(MediaStatus.PENDING_DELETE);
            assertThat(outboxRepository.findByMediaId(expectedQueued.getId())).isPresent();
        }

        // Snapshot-protected reply media is detached and RETAINED without outbox
        assertThat(mediaLinkRepository.existsByMediaId(protectedReplyMedia.getId())).isFalse();
        assertThat(mediaFileRepository.findById(protectedReplyMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.findByMediaId(protectedReplyMedia.getId())).isEmpty();

        // Shared media remains ATTACHED via otherPost's comment without outbox
        assertThat(mediaLinkRepository.existsByMediaId(sharedMedia.getId())).isTrue();
        assertThat(mediaFileRepository.findById(sharedMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.findByMediaId(sharedMedia.getId())).isEmpty();
    }

    @Test
    void deletePostRollsBackPostAndCommentMediaDetachWhenStatusUpdateFails() {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Post for cascade rollback test")
            .status(SocialPostStatus.PUBLISHED)
            .build());
        MediaFile postMedia = createPendingAttachMedia(author, MediaPurpose.SOCIAL_POST, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.SOCIAL_POST,
            post.getId(),
            List.of(new MediaAttachItem(postMedia.getId(), 0))
        );

        SocialComment comment = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .authorUser(otherUser)
            .depth(0)
            .content("Comment for cascade rollback test")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        MediaFile commentMedia = createPendingAttachMedia(otherUser, MediaPurpose.SOCIAL_COMMENT, MediaType.IMAGE, "image/jpeg");
        mediaLinkService.attachMedia(
            otherUser.getId(),
            MediaEntityType.SOCIAL_COMMENT,
            comment.getId(),
            List.of(new MediaAttachItem(commentMedia.getId(), 0))
        );

        doThrow(new DataAccessResourceFailureException("Simulated failure saving deleted post"))
            .when(socialPostRepository)
            .saveAndFlush(any(SocialPost.class));

        try {
            assertThatThrownBy(() -> socialPostService.deletePost(author.getId(), post.getId()))
                .isInstanceOf(DataAccessResourceFailureException.class);
        } finally {
            reset(socialPostRepository);
        }

        SocialPost persisted = socialPostRepository.findById(post.getId()).orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(SocialPostStatus.PUBLISHED);
        assertThat(persisted.getDeletedAt()).isNull();
        for (MediaFile media : List.of(postMedia, commentMedia)) {
            assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isTrue();
            assertThat(mediaFileRepository.findById(media.getId()).orElseThrow().getStatus())
                .isEqualTo(MediaStatus.ATTACHED);
            assertThat(outboxRepository.findByMediaId(media.getId())).isEmpty();
        }

        socialPostService.deletePost(author.getId(), post.getId());
    }

    private MediaFile createPendingAttachMedia(
        User owner,
        MediaPurpose purpose,
        MediaType mediaType,
        String mimeType
    ) {
        String key = "public/" + purpose.name().toLowerCase().replace('_', '-') + "/" + UUID.randomUUID()
            + (mediaType == MediaType.IMAGE ? ".jpg" : ".mp4");
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(mediaType)
            .storageKey(key)
            .originalFilename(mediaType == MediaType.IMAGE ? "test.jpg" : "test.mp4")
            .mimeType(mimeType)
            .sizeBytes(1024L)
            .status(MediaStatus.PENDING_ATTACH)
            .expiresAt(LocalDateTime.now().plusHours(24))
            .build());
    }
}
