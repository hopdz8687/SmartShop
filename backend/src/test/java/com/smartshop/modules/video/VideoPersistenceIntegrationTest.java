package com.smartshop.modules.video;

import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.entity.VideoComment;
import com.smartshop.modules.video.entity.VideoLike;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoLikeRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class VideoPersistenceIntegrationTest {

    @Autowired
    private VideoRepository videoRepository;

    @Autowired
    private VideoLikeRepository videoLikeRepository;

    @Autowired
    private VideoCommentRepository videoCommentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private User publisher;
    private User viewer;
    private Product product;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        publisher = userRepository.save(User.builder()
            .email("vid-pub-" + suffix + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Publisher " + suffix)
            .status(UserStatus.ACTIVE)
            .build());

        viewer = userRepository.save(User.builder()
            .email("vid-view-" + suffix + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Viewer " + suffix)
            .status(UserStatus.ACTIVE)
            .build());

        Store store = storeRepository.save(Store.builder()
            .user(publisher)
            .storeName("Video Store " + suffix)
            .slug("video-store-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());

        Category category = categoryRepository.save(Category.builder()
            .name("Video Cat " + suffix)
            .slug("video-cat-" + suffix)
            .status(CategoryStatus.ACTIVE)
            .build());

        product = productRepository.save(Product.builder()
            .store(store)
            .category(category)
            .name("Tagged Product " + suffix)
            .slug("tagged-product-" + suffix)
            .status(ProductStatus.ACTIVE)
            .build());
    }

    @Test
    void persistsAndQueriesVideosWithDeterministicFeedOrderAndOptionalProduct() {
        LocalDateTime sameTime = LocalDateTime.of(2026, 12, 2, 10, 0, 0);

        Video older = videoRepository.saveAndFlush(Video.builder()
            .user(publisher)
            .product(null)
            .caption("No product")
            .createdAt(sameTime)
            .build());

        Video newer = videoRepository.saveAndFlush(Video.builder()
            .user(publisher)
            .product(product)
            .caption("With product")
            .createdAt(sameTime)
            .build());

        Video loaded = videoRepository.findWithDetailsById(newer.getId()).orElseThrow();
        assertThat(loaded.getUser().getId()).isEqualTo(publisher.getId());
        assertThat(loaded.getProduct().getId()).isEqualTo(product.getId());

        List<Video> firstPage = videoRepository.findFeedFirstPage(PageRequest.of(0, 1));
        assertThat(firstPage).hasSize(1);
        assertThat(firstPage.get(0).getId()).isEqualTo(newer.getId());

        List<Video> afterCursor = videoRepository.findFeedAfterCursor(
            firstPage.get(0).getCreatedAt(),
            firstPage.get(0).getId(),
            PageRequest.of(0, 10)
        );
        assertThat(afterCursor).extracting(Video::getId).contains(older.getId());
        assertThat(afterCursor).extracting(Video::getId).doesNotContain(newer.getId());

        Page<Video> ownVideos = videoRepository.findByUserIdOrderByCreatedAtDescIdDesc(
            publisher.getId(),
            PageRequest.of(0, 10)
        );
        assertThat(ownVideos.getTotalElements()).isEqualTo(2);
        assertThat(ownVideos.getContent()).extracting(Video::getId)
            .containsExactly(newer.getId(), older.getId());
    }

    @Test
    void enforcesUniqueLikeAndPersistsCommentsAndHardDeletesVideoSafely() {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(publisher)
            .product(product)
            .caption("Demo video")
            .build());

        videoLikeRepository.saveAndFlush(VideoLike.builder()
            .video(video)
            .user(viewer)
            .build());

        assertThat(videoLikeRepository.existsByVideoIdAndUserId(video.getId(), viewer.getId())).isTrue();
        assertThat(videoLikeRepository.countByVideoId(video.getId())).isEqualTo(1L);
        assertThat(videoLikeRepository.findLikedVideoIdsByUserIdAndVideoIdIn(viewer.getId(), List.of(video.getId())))
            .containsExactly(video.getId());

        assertThatThrownBy(() -> videoLikeRepository.saveAndFlush(VideoLike.builder()
            .video(video)
            .user(viewer)
            .build()))
            .isInstanceOf(DataIntegrityViolationException.class);

        VideoComment c1 = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(viewer)
            .content("First comment")
            .build());
        VideoComment c2 = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(publisher)
            .content("Second comment")
            .build());

        Page<VideoComment> comments = videoCommentRepository.findByVideoIdOrderByCreatedAtAscIdAsc(
            video.getId(),
            PageRequest.of(0, 10)
        );
        assertThat(comments.getContent()).extracting(VideoComment::getId)
            .containsExactly(c1.getId(), c2.getId());

        transactionTemplate.executeWithoutResult(status -> {
            Video locked = videoRepository.lockByIdForUpdate(video.getId()).orElseThrow();
            videoLikeRepository.deleteByVideoId(locked.getId());
            videoCommentRepository.deleteByVideoId(locked.getId());
            videoRepository.delete(locked);
        });

        assertThat(videoRepository.findById(video.getId())).isEmpty();
        assertThat(videoLikeRepository.countByVideoId(video.getId())).isZero();
        assertThat(videoCommentRepository.countByVideoId(video.getId())).isZero();
        assertThat(userRepository.findById(publisher.getId())).isPresent();
        assertThat(productRepository.findById(product.getId())).isPresent();
    }
}
