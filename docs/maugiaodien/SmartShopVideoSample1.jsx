import React, { useState, useRef, useEffect } from "react";
import {
  Film,
  Plus,
  Heart,
  MessageCircle,
  MoreVertical,
  Volume2,
  VolumeX,
  Maximize2,
  ChevronUp,
  ChevronDown,
  X,
  Send,
  ImagePlus,
  Trash2,
  CornerDownRight,
  ShoppingBag,
  AlertTriangle,
} from "lucide-react";

/**
 * UI REFERENCE — SmartShop Video (Mẫu 1: Immersive Short-Video)
 * ---------------------------------------------------------------------------
 * File này là mẫu giao diện chuẩn responsive (Desktop + Mobile) để làm
 * blueprint refactor cho trang `/videos` của dự án SmartShop.
 *
 * Khi tích hợp vào dự án thật:
 * 1. Điều chỉnh chiều cao Navbar trong `VIEWPORT_HEIGHT_CLASS` theo thực tế.
 * 2. Thay MOCK_VIDEOS và các hàm handler bằng API / state / router thật.
 * 3. Giữ nguyên cấu trúc bố cục, Ambient Blur, Mobile Floating Pills,
 *    Desktop Toggle Comment Panel, Mobile Bottom Sheet và Menu xóa an toàn.
 */

const VIEWPORT_HEIGHT_CLASS = "h-[calc(100dvh-56px)] md:h-[calc(100dvh-64px)]";

// Dữ liệu minh họa cấu trúc prop (thay bằng dữ liệu API thật của SmartShop)
const MOCK_VIDEOS = [
  {
    id: 1,
    videoUrl: "",
    posterUrl:
      "https://images.unsplash.com/photo-1511707171634-5f897ff02aa9?auto=format&fit=crop&w=900&q=80",
    author: {
      name: "Mai Văn Hợp",
      avatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Hop",
      isCurrentUser: true,
    },
    createdAt: "3 ngày trước",
    caption:
      "Thức khuya thực chất là một loại sống tốt. Review nhanh mẫu máy pin trâu chơi game cực mượt trên SmartShop!",
    likesCount: 3,
    isLiked: true,
    product: {
      id: 101,
      name: "Điện thoại Vivo iQOO Z10 Turbo Plus (Dimensity 9400 Plus)",
      price: "11.250.000 ₫",
      image:
        "https://images.unsplash.com/photo-1598327105666-5b89351aff97?auto=format&fit=crop&w=200&q=80",
    },
    comments: [
      {
        id: 11,
        authorName: "Nguyễn Linh",
        authorAvatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Linh",
        isOwner: false,
        createdAt: "3 ngày trước",
        content: "ok beo",
        likes: 1,
        mediaUrl: null,
        replies: [],
      },
      {
        id: 12,
        authorName: "Mai Văn Hợp",
        authorAvatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Hop",
        isOwner: true,
        createdAt: "3 ngày trước",
        content: "Vậy nên chúng ta hãy thức khuya",
        likes: 0,
        mediaUrl: null,
        replies: [
          {
            id: 13,
            authorName: "Mai Văn Hợp",
            authorAvatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Hop",
            isOwner: true,
            createdAt: "21 giờ trước",
            content: "",
            likes: 2,
            mediaUrl:
              "https://images.unsplash.com/photo-1574629810360-7efbbe195018?auto=format&fit=crop&w=500&q=80",
          },
        ],
      },
    ],
  },
];

export default function SmartShopVideoSample1({
  videos = MOCK_VIDEOS,
  activeTab = "discover", // "discover" | "mine"
  onTabChange = () => {},
  onOpenUploadModal = () => {},
  onViewProduct = () => {},
  onToggleLike = () => {},
  onSubmitComment = () => {},
  onDeleteComment = () => {},
  onDeleteVideo = () => {},
}) {
  const [currentIndex, setCurrentIndex] = useState(0);
  const [isMuted, setIsMuted] = useState(false);
  const [isCaptionExpanded, setIsCaptionExpanded] = useState(false);

  // Desktop: mặc định mở panel bình luận trên màn rộng, bấm icon Bình luận để đóng/mở
  const [isDesktopCommentsOpen, setIsDesktopCommentsOpen] = useState(true);
  // Mobile: Bottom Sheet bình luận
  const [isMobileCommentsOpen, setIsMobileCommentsOpen] = useState(false);

  // Menu ⋮ & Modal xác nhận xóa video
  const [isMoreMenuOpen, setIsMoreMenuOpen] = useState(false);
  const [deleteTargetVideo, setDeleteTargetVideo] = useState(null);

  // Bình luận & Lightbox ảnh
  const [commentText, setCommentText] = useState("");
  const [replyingTo, setReplyingTo] = useState(null); // { id, authorName }
  const [lightboxImage, setLightboxImage] = useState(null);

  const videoRef = useRef(null);
  const touchStartY = useRef(null);

  const currentVideo = videos[currentIndex] || null;
  const totalVideos = videos.length;

  const totalCommentsCount = currentVideo
    ? currentVideo.comments.reduce(
        (acc, c) => acc + 1 + (c.replies ? c.replies.length : 0),
        0
      )
    : 0;

  const goPrev = () => {
    if (currentIndex > 0) {
      setCurrentIndex((prev) => prev - 1);
      setIsCaptionExpanded(false);
      setIsMoreMenuOpen(false);
      setReplyingTo(null);
    }
  };

  const goNext = () => {
    if (currentIndex < totalVideos - 1) {
      setCurrentIndex((prev) => prev + 1);
      setIsCaptionExpanded(false);
      setIsMoreMenuOpen(false);
      setReplyingTo(null);
    }
  };

  // Điều hướng bằng phím mũi tên Lên/Xuống trên Desktop (khi không gõ input)
  useEffect(() => {
    const handleKeyDown = (e) => {
      const tag = document.activeElement?.tagName?.toLowerCase();
      if (tag === "input" || tag === "textarea") return;
      if (e.key === "ArrowUp") {
        e.preventDefault();
        goPrev();
      } else if (e.key === "ArrowDown") {
        e.preventDefault();
        goNext();
      }
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => window.removeEventListener("keydown", handleKeyDown);
  }, [currentIndex, totalVideos]);

  // Bắt sự kiện vuốt dọc chuyển video trên Mobile
  const handleTouchStart = (e) => {
    touchStartY.current = e.touches[0].clientY;
  };

  const handleTouchEnd = (e) => {
    if (touchStartY.current === null) return;
    const deltaY = touchStartY.current - e.changedTouches[0].clientY;
    if (deltaY > 50) goNext();
    else if (deltaY < -50) goPrev();
    touchStartY.current = null;
  };

  const handleFullscreen = () => {
    const el = videoRef.current;
    if (!el) return;
    if (el.requestFullscreen) el.requestFullscreen();
  };

  const handleCommentSubmit = (e) => {
    e.preventDefault();
    const trimmed = commentText.trim();
    if (!trimmed || !currentVideo) return;
    onSubmitComment({
      videoId: currentVideo.id,
      content: trimmed,
      parentId: replyingTo?.id || null,
    });
    setCommentText("");
    setReplyingTo(null);
  };

  const renderCommentPanelContent = (isMobile = false) => (
    <div className="flex h-full flex-col bg-white">
      {/* Thanh kéo trên Mobile Bottom Sheet */}
      {isMobile && (
        <div className="flex justify-center pt-2.5 pb-1">
          <div className="h-1 w-10 rounded-full bg-slate-300" />
        </div>
      )}

      {/* Header khung bình luận */}
      <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3 shrink-0">
        <div className="flex items-center gap-2">
          <MessageCircle className="h-4 w-4 text-blue-600" />
          <h3 className="text-sm font-semibold text-slate-900">
            Bình luận{" "}
            <span className="font-normal text-slate-500">
              ({totalCommentsCount})
            </span>
          </h3>
        </div>
        <button
          type="button"
          onClick={() =>
            isMobile
              ? setIsMobileCommentsOpen(false)
              : setIsDesktopCommentsOpen(false)
          }
          className="rounded-lg p-1.5 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-700"
          aria-label="Đóng bình luận"
        >
          <X className="h-4 w-4" />
        </button>
      </div>

      {/* Danh sách bình luận — CHỈ VÙNG NÀY ĐƯỢC CUỘN */}
      <div className="flex-1 overflow-y-auto px-4 py-3 space-y-4">
        {currentVideo?.comments?.length === 0 ? (
          <div className="flex h-full flex-col items-center justify-center text-center text-slate-400 py-10">
            <MessageCircle className="mb-2 h-8 w-8 opacity-40" />
            <p className="text-sm">Chưa có bình luận nào. Hãy mở lời trước!</p>
          </div>
        ) : (
          currentVideo?.comments?.map((comment) => (
            <div key={comment.id} className="space-y-2.5">
              {/* Bình luận cha */}
              <div className="flex items-start gap-2.5 group">
                <img
                  src={comment.authorAvatar}
                  alt={comment.authorName}
                  className="h-8 w-8 rounded-full object-cover bg-slate-100 shrink-0"
                />
                <div className="min-w-0 flex-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-semibold text-slate-900 truncate">
                      {comment.authorName}
                    </span>
                    <div className="flex items-center gap-1.5 shrink-0">
                      <span className="text-[11px] text-slate-400">
                        {comment.createdAt}
                      </span>
                      {comment.isOwner && (
                        <button
                          type="button"
                          onClick={() => onDeleteComment(comment.id)}
                          className="rounded p-1 text-slate-400 transition-colors hover:bg-red-50 hover:text-red-500 md:opacity-0 md:group-hover:opacity-100"
                          title="Xóa bình luận"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      )}
                    </div>
                  </div>

                  {comment.content && (
                    <p className="mt-0.5 text-sm text-slate-700 break-words leading-relaxed">
                      {comment.content}
                    </p>
                  )}

                  {comment.mediaUrl && (
                    <img
                      src={comment.mediaUrl}
                      alt="Ảnh bình luận"
                      onClick={() => setLightboxImage(comment.mediaUrl)}
                      className="mt-2 max-h-40 w-auto max-w-[220px] rounded-xl border border-slate-200 object-cover cursor-zoom-in transition-opacity hover:opacity-90"
                    />
                  )}

                  <div className="mt-1.5 flex items-center gap-4 text-xs text-slate-500">
                    <button
                      type="button"
                      className="inline-flex items-center gap-1 hover:text-rose-500 transition-colors"
                    >
                      <Heart className="h-3.5 w-3.5" />
                      {comment.likes > 0 && <span>{comment.likes}</span>}
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        setReplyingTo({
                          id: comment.id,
                          authorName: comment.authorName,
                        })
                      }
                      className="inline-flex items-center gap-1 font-medium hover:text-blue-600 transition-colors"
                    >
                      <CornerDownRight className="h-3.5 w-3.5" />
                      Trả lời
                    </button>
                  </div>
                </div>
              </div>

              {/* Danh sách trả lời lồng nhau */}
              {comment.replies?.length > 0 && (
                <div className="ml-9 space-y-3 border-l-2 border-slate-100 pl-3">
                  {comment.replies.map((reply) => (
                    <div key={reply.id} className="flex items-start gap-2 group">
                      <img
                        src={reply.authorAvatar}
                        alt={reply.authorName}
                        className="h-7 w-7 rounded-full object-cover bg-slate-100 shrink-0"
                      />
                      <div className="min-w-0 flex-1">
                        <div className="flex items-center justify-between gap-2">
                          <span className="text-xs font-semibold text-slate-900 truncate">
                            {reply.authorName}
                          </span>
                          <div className="flex items-center gap-1.5 shrink-0">
                            <span className="text-[11px] text-slate-400">
                              {reply.createdAt}
                            </span>
                            {reply.isOwner && (
                              <button
                                type="button"
                                onClick={() => onDeleteComment(reply.id)}
                                className="rounded p-1 text-slate-400 transition-colors hover:bg-red-50 hover:text-red-500 md:opacity-0 md:group-hover:opacity-100"
                                title="Xóa bình luận"
                              >
                                <Trash2 className="h-3.5 w-3.5" />
                              </button>
                            )}
                          </div>
                        </div>
                        {reply.content && (
                          <p className="mt-0.5 text-sm text-slate-700 break-words">
                            {reply.content}
                          </p>
                        )}
                        {reply.mediaUrl && (
                          <img
                            src={reply.mediaUrl}
                            alt="Ảnh phản hồi"
                            onClick={() => setLightboxImage(reply.mediaUrl)}
                            className="mt-1.5 max-h-40 w-auto max-w-[220px] rounded-xl border border-slate-200 object-cover cursor-zoom-in transition-opacity hover:opacity-90"
                          />
                        )}
                      </div>
                    </div>
                  ))}
                </div>
              )}
            </div>
          ))
        )}
      </div>

      {/* Khu vực viết bình luận gọn gàng */}
      <div className="border-t border-slate-100 bg-white px-3 py-2.5 shrink-0">
        {replyingTo && (
          <div className="mb-2 flex items-center justify-between rounded-lg bg-blue-50 px-2.5 py-1 text-xs text-blue-700">
            <span>
              Đang trả lời <strong>{replyingTo.authorName}</strong>
            </span>
            <button
              type="button"
              onClick={() => setReplyingTo(null)}
              className="rounded p-0.5 hover:bg-blue-100"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        )}

        <form onSubmit={handleCommentSubmit} className="flex items-center gap-2">
          <button
            type="button"
            title="Đính kèm tối đa 1 ảnh hoặc 1 video"
            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-slate-200 text-slate-500 transition-colors hover:border-blue-300 hover:bg-blue-50 hover:text-blue-600"
          >
            <ImagePlus className="h-4 w-4" />
          </button>

          <div className="relative flex-1">
            <input
              type="text"
              value={commentText}
              maxLength={1000}
              onChange={(e) => setCommentText(e.target.value)}
              placeholder="Viết bình luận..."
              className="h-9 w-full rounded-full border border-slate-200 bg-slate-50 px-3.5 pr-12 text-sm text-slate-800 placeholder:text-slate-400 focus:border-blue-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/15"
            />
            {commentText.length > 0 && (
              <span className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-[10px] text-slate-400">
                {commentText.length}/1000
              </span>
            )}
          </div>

          <button
            type="submit"
            disabled={!commentText.trim()}
            className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-blue-600 text-white transition-colors hover:bg-blue-700 disabled:bg-blue-300 disabled:cursor-not-allowed"
            aria-label="Gửi bình luận"
          >
            <Send className="h-4 w-4" />
          </button>
        </form>
      </div>
    </div>
  );

  return (
    <div
      className={`${VIEWPORT_HEIGHT_CLASS} flex flex-col overflow-hidden bg-slate-50`}
    >
      {/* 1. DESKTOP TOP BAR (mỏng gọn 1 dòng — ẩn hoàn toàn trên Mobile) */}
      <header className="hidden md:flex h-14 shrink-0 items-center justify-between border-b border-slate-200 bg-white/95 px-5 backdrop-blur-sm">
        <div className="flex items-center gap-2.5">
          <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-blue-50 text-blue-600">
            <Film className="h-4 w-4" />
          </div>
          <span className="text-sm font-bold text-slate-900">
            SmartShop Video
          </span>
        </div>

        {/* Tab chuyển chế độ dạng Segmented Pill */}
        <div className="flex items-center rounded-full bg-slate-100 p-1">
          <button
            type="button"
            onClick={() => onTabChange("discover")}
            className={`rounded-full px-4 py-1 text-xs font-semibold transition-all ${
              activeTab === "discover"
                ? "bg-white text-blue-600 shadow-xs"
                : "text-slate-600 hover:text-slate-900"
            }`}
          >
            Khám phá
          </button>
          <button
            type="button"
            onClick={() => onTabChange("mine")}
            className={`rounded-full px-4 py-1 text-xs font-semibold transition-all ${
              activeTab === "mine"
                ? "bg-white text-blue-600 shadow-xs"
                : "text-slate-600 hover:text-slate-900"
            }`}
          >
            Video của tôi
          </button>
        </div>

        <button
          type="button"
          onClick={onOpenUploadModal}
          className="inline-flex items-center gap-1.5 rounded-xl bg-blue-600 px-3.5 py-2 text-xs font-semibold text-white shadow-xs transition-colors hover:bg-blue-700"
        >
          <Plus className="h-4 w-4" />
          Đăng video
        </button>
      </header>

      {/* 2. KHU VỰC CHÍNH (VIDEO STAGE + DESKTOP COMMENT PANEL) */}
      <div className="flex min-h-0 flex-1 overflow-hidden">
        {/* Sân khấu phát video */}
        <main className="relative flex min-w-0 flex-1 items-center justify-center md:gap-5 md:px-6 md:py-4">
          {!currentVideo ? (
            <div className="text-center text-slate-500">
              <p className="text-sm">Chưa có video nào để hiển thị.</p>
            </div>
          ) : (
            <>
              {/* Cụm chuyển video lên/xuống (chỉ Desktop) */}
              <div className="hidden md:flex flex-col items-center gap-2 rounded-full border border-slate-200 bg-white px-1.5 py-2 shadow-xs">
                <button
                  type="button"
                  onClick={goPrev}
                  disabled={currentIndex === 0}
                  className="flex h-8 w-8 items-center justify-center rounded-full text-slate-700 transition-colors hover:bg-slate-100 disabled:opacity-30"
                  aria-label="Video trước"
                >
                  <ChevronUp className="h-5 w-5" />
                </button>
                <span className="text-[11px] font-semibold text-slate-500 tabular-nums">
                  {currentIndex + 1}/{totalVideos}
                </span>
                <button
                  type="button"
                  onClick={goNext}
                  disabled={currentIndex === totalVideos - 1}
                  className="flex h-8 w-8 items-center justify-center rounded-full text-slate-700 transition-colors hover:bg-slate-100 disabled:opacity-30"
                  aria-label="Video tiếp theo"
                >
                  <ChevronDown className="h-5 w-5" />
                </button>
              </div>

              {/* KHUNG TRÌNH PHÁT VIDEO (Mobile: tràn viền 100%, Desktop: khung 9:16 nổi) */}
              <div
                onTouchStart={handleTouchStart}
                onTouchEnd={handleTouchEnd}
                className="relative h-full w-full overflow-hidden bg-slate-950 md:max-h-[780px] md:w-auto md:aspect-[9/16] md:rounded-2xl md:shadow-2xl"
              >
                {/* Lớp nền mờ Ambient Blur (thay thế 2 dải đen đặc cho video 16:9 / 1:1) */}
                {currentVideo.posterUrl && (
                  <img
                    src={currentVideo.posterUrl}
                    alt=""
                    aria-hidden="true"
                    className="pointer-events-none absolute inset-0 h-full w-full scale-110 object-cover opacity-45 blur-2xl"
                  />
                )}

                {/* Thẻ Video chính */}
                {currentVideo.videoUrl ? (
                  <video
                    ref={videoRef}
                    src={currentVideo.videoUrl}
                    poster={currentVideo.posterUrl}
                    muted={isMuted}
                    loop
                    playsInline
                    autoPlay
                    className="relative z-10 h-full w-full object-contain"
                  />
                ) : (
                  <img
                    src={currentVideo.posterUrl}
                    alt={currentVideo.caption}
                    className="relative z-10 h-full w-full object-contain"
                  />
                )}

                {/* MOBILE FLOATING PILLS (thay header trắng để không bị Navbar đè) */}
                <div className="md:hidden absolute inset-x-3 top-3 z-30 flex items-center justify-between">
                  <div className="flex items-center rounded-full border border-white/15 bg-black/40 p-0.5 backdrop-blur-md">
                    <button
                      type="button"
                      onClick={() => onTabChange("discover")}
                      className={`rounded-full px-3 py-1 text-xs font-semibold transition-all ${
                        activeTab === "discover"
                          ? "bg-white text-slate-900"
                          : "text-white/85"
                      }`}
                    >
                      Khám phá
                    </button>
                    <button
                      type="button"
                      onClick={() => onTabChange("mine")}
                      className={`rounded-full px-3 py-1 text-xs font-semibold transition-all ${
                        activeTab === "mine"
                          ? "bg-white text-slate-900"
                          : "text-white/85"
                      }`}
                    >
                      Của tôi
                    </button>
                  </div>

                  <button
                    type="button"
                    onClick={onOpenUploadModal}
                    className="inline-flex items-center gap-1 rounded-full border border-white/15 bg-blue-600/90 px-3 py-1.5 text-xs font-semibold text-white backdrop-blur-md"
                  >
                    <Plus className="h-3.5 w-3.5" />
                    Đăng
                  </button>
                </div>

                {/* Nút điều khiển âm lượng & toàn màn hình */}
                <div className="absolute inset-x-3 top-14 md:top-3 z-20 flex items-center justify-between">
                  <button
                    type="button"
                    onClick={() => setIsMuted((prev) => !prev)}
                    className="flex h-8 w-8 items-center justify-center rounded-full bg-black/40 text-white backdrop-blur-md transition-colors hover:bg-black/60"
                    aria-label={isMuted ? "Bật âm thanh" : "Tắt âm thanh"}
                  >
                    {isMuted ? (
                      <VolumeX className="h-4 w-4" />
                    ) : (
                      <Volume2 className="h-4 w-4" />
                    )}
                  </button>

                  <button
                    type="button"
                    onClick={handleFullscreen}
                    className="flex h-8 w-8 items-center justify-center rounded-full bg-black/40 text-white backdrop-blur-md transition-colors hover:bg-black/60"
                    aria-label="Toàn màn hình"
                  >
                    <Maximize2 className="h-4 w-4" />
                  </button>
                </div>

                {/* Gradient tối đáy giúp chữ trắng và thẻ SP luôn sắc nét */}
                <div className="pointer-events-none absolute inset-x-0 bottom-0 z-10 h-56 bg-gradient-to-t from-black/85 via-black/40 to-transparent" />

                {/* Lớp phủ thông tin tác giả + Caption + Thẻ sản phẩm */}
                <div className="absolute inset-x-3 bottom-4 z-20 max-w-[calc(100%-68px)] md:max-w-full space-y-2.5">
                  <div className="flex items-center gap-2">
                    <img
                      src={currentVideo.author.avatar}
                      alt={currentVideo.author.name}
                      className="h-9 w-9 rounded-full border border-white/40 object-cover"
                    />
                    <div className="min-w-0">
                      <div className="flex items-center gap-1.5">
                        <span className="truncate text-sm font-semibold text-white">
                          {currentVideo.author.name}
                        </span>
                        {currentVideo.author.isCurrentUser && (
                          <span className="rounded-full bg-blue-600 px-2 py-0.5 text-[10px] font-semibold text-white">
                            Của bạn
                          </span>
                        )}
                      </div>
                      <p className="text-[11px] text-white/75">
                        {currentVideo.createdAt}
                      </p>
                    </div>
                  </div>

                  {currentVideo.caption && (
                    <p
                      onClick={() => setIsCaptionExpanded((prev) => !prev)}
                      className={`cursor-pointer text-xs sm:text-sm text-white/95 leading-snug ${
                        isCaptionExpanded ? "" : "line-clamp-2"
                      }`}
                    >
                      {currentVideo.caption}
                    </p>
                  )}

                  {/* Thẻ sản phẩm kính mờ nổi bật */}
                  {currentVideo.product && (
                    <div className="flex items-center gap-2.5 rounded-xl border border-white/15 bg-slate-950/65 p-2 backdrop-blur-md">
                      <img
                        src={currentVideo.product.image}
                        alt={currentVideo.product.name}
                        className="h-11 w-11 shrink-0 rounded-lg bg-white object-cover"
                      />
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-xs font-medium text-white">
                          {currentVideo.product.name}
                        </p>
                        <p className="text-xs font-bold text-amber-300">
                          {currentVideo.product.price}
                        </p>
                      </div>
                      <button
                        type="button"
                        onClick={() => onViewProduct(currentVideo.product)}
                        className="inline-flex shrink-0 items-center gap-1 rounded-lg bg-blue-600 px-2.5 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-blue-500"
                      >
                        <ShoppingBag className="h-3.5 w-3.5" />
                        Xem SP
                      </button>
                    </div>
                  )}
                </div>

                {/* CỤM NÚT TƯƠNG TÁC TRÊN MOBILE (góc dưới phải bên trong video) */}
                <div className="md:hidden absolute bottom-5 right-3 z-20 flex flex-col items-center gap-4">
                  <button
                    type="button"
                    onClick={() => onToggleLike(currentVideo.id)}
                    className="flex flex-col items-center gap-1 text-white"
                  >
                    <span
                      className={`flex h-11 w-11 items-center justify-center rounded-full backdrop-blur-md transition-transform active:scale-90 ${
                        currentVideo.isLiked
                          ? "bg-rose-500 text-white"
                          : "bg-black/45 text-white"
                      }`}
                    >
                      <Heart
                        className={`h-5 w-5 ${
                          currentVideo.isLiked ? "fill-current" : ""
                        }`}
                      />
                    </span>
                    <span className="text-xs font-semibold drop-shadow">
                      {currentVideo.likesCount}
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => setIsMobileCommentsOpen(true)}
                    className="flex flex-col items-center gap-1 text-white"
                  >
                    <span className="flex h-11 w-11 items-center justify-center rounded-full bg-black/45 backdrop-blur-md">
                      <MessageCircle className="h-5 w-5" />
                    </span>
                    <span className="text-xs font-semibold drop-shadow">
                      {totalCommentsCount}
                    </span>
                  </button>

                  {/* Menu ⋮ an toàn trên Mobile */}
                  {currentVideo.author.isCurrentUser && (
                    <div className="relative">
                      <button
                        type="button"
                        onClick={() => setIsMoreMenuOpen((prev) => !prev)}
                        className="flex h-10 w-10 items-center justify-center rounded-full bg-black/45 text-white backdrop-blur-md"
                        aria-label="Tùy chọn video"
                      >
                        <MoreVertical className="h-5 w-5" />
                      </button>

                      {isMoreMenuOpen && (
                        <div className="absolute bottom-12 right-0 w-40 rounded-xl border border-slate-200 bg-white p-1 shadow-xl">
                          <button
                            type="button"
                            onClick={() => {
                              setIsMoreMenuOpen(false);
                              setDeleteTargetVideo(currentVideo);
                            }}
                            className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-xs font-medium text-red-600 hover:bg-red-50"
                          >
                            <Trash2 className="h-4 w-4" />
                            Xóa video
                          </button>
                        </div>
                      )}
                    </div>
                  )}
                </div>
              </div>

              {/* CỤM NÚT TƯƠNG TÁC TRÊN DESKTOP (đặt gọn bên ngoài mép phải video) */}
              <div className="hidden md:flex flex-col items-center gap-4 self-end pb-4">
                <button
                  type="button"
                  onClick={() => onToggleLike(currentVideo.id)}
                  className="group flex flex-col items-center gap-1"
                >
                  <span
                    className={`flex h-12 w-12 items-center justify-center rounded-full border shadow-xs transition-all ${
                      currentVideo.isLiked
                        ? "border-rose-200 bg-rose-500 text-white"
                        : "border-slate-200 bg-white text-slate-700 group-hover:border-rose-200 group-hover:text-rose-500"
                    }`}
                  >
                    <Heart
                      className={`h-5 w-5 ${
                        currentVideo.isLiked ? "fill-current" : ""
                      }`}
                    />
                  </span>
                  <span className="text-xs font-semibold text-slate-600">
                    {currentVideo.likesCount}
                  </span>
                </button>

                <button
                  type="button"
                  onClick={() => setIsDesktopCommentsOpen((prev) => !prev)}
                  className="group flex flex-col items-center gap-1"
                >
                  <span
                    className={`flex h-12 w-12 items-center justify-center rounded-full border shadow-xs transition-all ${
                      isDesktopCommentsOpen
                        ? "border-blue-200 bg-blue-50 text-blue-600"
                        : "border-slate-200 bg-white text-slate-700 group-hover:border-blue-200 group-hover:text-blue-600"
                    }`}
                  >
                    <MessageCircle className="h-5 w-5" />
                  </span>
                  <span className="text-xs font-semibold text-slate-600">
                    {totalCommentsCount}
                  </span>
                </button>

                {currentVideo.author.isCurrentUser && (
                  <div className="relative">
                    <button
                      type="button"
                      onClick={() => setIsMoreMenuOpen((prev) => !prev)}
                      className="flex h-11 w-11 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-600 shadow-xs transition-colors hover:bg-slate-100"
                      aria-label="Tùy chọn video"
                    >
                      <MoreVertical className="h-5 w-5" />
                    </button>

                    {isMoreMenuOpen && (
                      <div className="absolute bottom-13 right-0 z-30 w-44 rounded-xl border border-slate-200 bg-white p-1.5 shadow-xl">
                        <button
                          type="button"
                          onClick={() => {
                            setIsMoreMenuOpen(false);
                            setDeleteTargetVideo(currentVideo);
                          }}
                          className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-left text-xs font-medium text-red-600 hover:bg-red-50"
                        >
                          <Trash2 className="h-4 w-4" />
                          Xóa video này
                        </button>
                      </div>
                    )}
                  </div>
                )}
              </div>
            </>
          )}
        </main>

        {/* 3. DESKTOP COMMENT TOGGLE PANEL */}
        {isDesktopCommentsOpen && currentVideo && (
          <aside className="hidden md:flex h-full w-[360px] lg:w-[400px] shrink-0 flex-col border-l border-slate-200 bg-white">
            {renderCommentPanelContent(false)}
          </aside>
        )}
      </div>

      {/* 4. MOBILE COMMENT BOTTOM SHEET */}
      {isMobileCommentsOpen && currentVideo && (
        <div className="md:hidden fixed inset-0 z-50 flex flex-col justify-end bg-black/50 backdrop-blur-[2px]">
          <div
            className="flex-1"
            onClick={() => setIsMobileCommentsOpen(false)}
          />
          <div className="h-[75dvh] overflow-hidden rounded-t-2xl bg-white shadow-2xl">
            {renderCommentPanelContent(true)}
          </div>
        </div>
      )}

      {/* 5. LIGHTBOX PHÓNG TO ẢNH BÌNH LUẬN */}
      {lightboxImage && (
        <div
          onClick={() => setLightboxImage(null)}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-4 backdrop-blur-xs"
        >
          <button
            type="button"
            onClick={() => setLightboxImage(null)}
            className="absolute right-4 top-4 rounded-full bg-white/15 p-2 text-white hover:bg-white/25"
            aria-label="Đóng ảnh"
          >
            <X className="h-5 w-5" />
          </button>
          <img
            src={lightboxImage}
            alt="Phóng to ảnh bình luận"
            onClick={(e) => e.stopPropagation()}
            className="max-h-[85dvh] max-w-[92vw] rounded-xl object-contain shadow-2xl"
          />
        </div>
      )}

      {/* 6. DIALOG XÁC NHẬN XÓA VIDEO AN TOÀN */}
      {deleteTargetVideo && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 backdrop-blur-[2px]">
          <div className="w-full max-w-sm rounded-2xl bg-white p-5 shadow-2xl">
            <div className="flex items-center gap-3">
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-red-50 text-red-600">
                <AlertTriangle className="h-5 w-5" />
              </div>
              <div>
                <h4 className="text-sm font-bold text-slate-900">
                  Xóa video này?
                </h4>
                <p className="text-xs text-slate-500">
                  Hành động này không thể hoàn tác.
                </p>
              </div>
            </div>
            <div className="mt-5 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setDeleteTargetVideo(null)}
                className="rounded-xl border border-slate-200 px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                Hủy
              </button>
              <button
                type="button"
                onClick={() => {
                  onDeleteVideo(deleteTargetVideo.id);
                  setDeleteTargetVideo(null);
                }}
                className="rounded-xl bg-red-600 px-4 py-2 text-xs font-semibold text-white hover:bg-red-700"
              >
                Xác nhận xóa
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
