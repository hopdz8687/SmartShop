import React, { useState, useRef } from "react";
import {
  Sparkles,
  Image as ImageIcon,
  Tag,
  Flame,
  Clock,
  User,
  MoreHorizontal,
  ThumbsUp,
  MessageCircle,
  Share2,
  ChevronRight,
  ArrowLeft,
  Send,
  ImagePlus,
  Pencil,
  Trash2,
  X,
  ShoppingBag,
  FileText,
  CornerDownRight,
} from "lucide-react";

/**
 * UI REFERENCE — Bảng tin SmartShop (Mẫu 3: Mobile-First Full-Bleed + Clean Desktop)
 * ---------------------------------------------------------------------------
 * File mẫu giao diện chuẩn responsive cho trang Bảng tin (`/feed` hoặc `/posts`)
 * và trang Chi tiết bài viết & Bình luận của dự án SmartShop.
 *
 * Điểm cốt lõi cần bám sát khi tích hợp:
 * 1. Desktop (md+): 2 cột căn giữa gọn (Feed chính + Sticky Sidebar phải),
 *    Quick Composer đầu trang, tab lọc Nổi bật / Mới nhất / Bài viết của tôi.
 * 2. Mobile (<md): Tràn viền 100% (Full-Bleed), phân tách các bài bằng dải
 *    ngăn cách `h-2 bg-slate-100`, ảnh tràn rộng tối đa.
 * 3. Lưới ảnh chuẩn `object-cover` (khử viền trắng thừa ở mọi tỷ lệ 1/2/3/4+ ảnh).
 * 4. Thẻ sản phẩm gắn kèm trượt ngang 1 hàng (không bị lẻ hàng khi có 3 SP).
 * 5. Thanh hành động chia 3 cột đều (hết lỗi chồng icon lên nút Bình luận trên Mobile).
 * 6. Bình luận siêu gọn 1 dòng thao tác (giấu Sửa/Xóa vào menu ⋯) và
 *    thanh nhập bình luận 1 hàng cố định đáy (`sticky bottom-0`) trên Mobile.
 */

const REACTIONS = [
  { key: "LIKE", emoji: "👍", label: "Thích", color: "text-blue-600" },
  { key: "LOVE", emoji: "❤️", label: "Yêu thích", color: "text-rose-500" },
  { key: "HAHA", emoji: "😂", label: "Haha", color: "text-amber-500" },
  { key: "WOW", emoji: "😮", label: "Wow", color: "text-amber-500" },
  { key: "SAD", emoji: "😢", label: "Buồn", color: "text-amber-500" },
  { key: "ANGRY", emoji: "😡", label: "Phẫn nộ", color: "text-orange-600" },
];

const MOCK_POSTS = [
  {
    id: 1,
    author: {
      name: "Mai Văn Hợp",
      initials: "VH",
      avatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Hop",
      isCurrentUser: true,
    },
    createdAt: "2 ngày trước",
    isEdited: true,
    content:
      "Cuộc sống đâu lường trước điều gì, tình yêu có thể đến rồi đi... chỉ có bộ sưu tập iQOO mới về trên SmartShop là vẫn đẹp nét căng ở đây thôi anh em ạ!",
    images: [
      "https://images.unsplash.com/photo-1598327105666-5b89351aff97?auto=format&fit=crop&w=700&q=80",
      "https://images.unsplash.com/photo-1511707171634-5f897ff02aa9?auto=format&fit=crop&w=700&q=80",
      "https://images.unsplash.com/photo-1610945415295-d9bbf067e59c?auto=format&fit=crop&w=700&q=80",
      "https://images.unsplash.com/photo-1592899677977-9c10ca588bbd?auto=format&fit=crop&w=700&q=80",
      "https://images.unsplash.com/photo-1580910051074-3eb694886505?auto=format&fit=crop&w=700&q=80",
    ],
    taggedProducts: [
      {
        id: 101,
        name: "Điện thoại Vivo iQOO Z10 Turbo Plus (Dimensity 9400 Plus)",
        price: "11.250.000 ₫",
        image:
          "https://images.unsplash.com/photo-1598327105666-5b89351aff97?auto=format&fit=crop&w=200&q=80",
      },
      {
        id: 102,
        name: "Điện thoại Vivo iQOO Z11 Turbo (Snapdragon 8 Gen 5)",
        price: "11.450.000 ₫",
        image:
          "https://images.unsplash.com/photo-1511707171634-5f897ff02aa9?auto=format&fit=crop&w=200&q=80",
      },
      {
        id: 103,
        name: "Điện thoại Vivo X200 Pro Mini",
        price: "13.950.000 ₫",
        image:
          "https://images.unsplash.com/photo-1610945415295-d9bbf067e59c?auto=format&fit=crop&w=200&q=80",
      },
    ],
    myReaction: "LIKE",
    reactionsSummary: { LIKE: 1, LOVE: 1, HAHA: 1 },
    commentsCount: 4,
    sharesCount: 2,
    comments: [
      {
        id: 1001,
        authorName: "Mai Văn Hợp",
        authorAvatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Hop",
        isOwner: true,
        createdAt: "1 ngày trước",
        content: "hay đấy",
        myReaction: "WOW",
        reactionsCount: 1,
        topReactionEmoji: "😮",
        mediaUrl: null,
        replies: [
          {
            id: 1002,
            authorName: "Mai Văn Hợp",
            authorAvatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Hop",
            isOwner: true,
            createdAt: "1 ngày trước",
            content: "máy pin trâu chiến game mượt thật sự",
            myReaction: null,
            reactionsCount: 0,
            topReactionEmoji: null,
            mediaUrl: null,
          },
        ],
      },
      {
        id: 1003,
        authorName: "Nguyễn Linh",
        authorAvatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Linh",
        isOwner: false,
        createdAt: "18 giờ trước",
        content: "Xin giá chuẩn bản 12/256GB với shop ơi",
        myReaction: null,
        reactionsCount: 2,
        topReactionEmoji: "❤️",
        mediaUrl: null,
        replies: [],
      },
    ],
  },
];

/* ============================================================================
 * 1. LƯỚI ẢNH CHUẨN OBJECT-COVER (1 / 2 / 3 / 4+ ảnh — khử sạch viền trắng)
 * ========================================================================== */
function PostMediaGrid({ images = [], onOpenImage }) {
  if (!images || images.length === 0) return null;

  const count = images.length;

  // 1 ảnh: giữ gọn tự nhiên, tràn mép đẹp
  if (count === 1) {
    return (
      <div className="mt-2.5 overflow-hidden bg-slate-100 md:mx-4 md:rounded-xl">
        <img
          src={images[0]}
          alt="Ảnh bài viết"
          onClick={() => onOpenImage(images[0])}
          className="max-h-[520px] w-full cursor-zoom-in object-cover"
        />
      </div>
    );
  }

  // 2 ảnh: 2 cột vuông bằng nhau
  if (count === 2) {
    return (
      <div className="mt-2.5 grid grid-cols-2 gap-0.5 overflow-hidden bg-slate-100 md:mx-4 md:gap-1 md:rounded-xl">
        {images.map((src, idx) => (
          <div key={idx} className="aspect-square overflow-hidden bg-slate-200">
            <img
              src={src}
              alt={`Ảnh ${idx + 1}`}
              onClick={() => onOpenImage(src)}
              className="h-full w-full cursor-zoom-in object-cover transition-transform duration-200 hover:scale-[1.02]"
            />
          </div>
        ))}
      </div>
    );
  }

  // 3 ảnh: 1 ảnh ngang trên + 2 ảnh vuông dưới
  if (count === 3) {
    return (
      <div className="mt-2.5 grid grid-cols-2 gap-0.5 overflow-hidden bg-slate-100 md:mx-4 md:gap-1 md:rounded-xl">
        <div className="col-span-2 aspect-[16/10] overflow-hidden bg-slate-200">
          <img
            src={images[0]}
            alt="Ảnh 1"
            onClick={() => onOpenImage(images[0])}
            className="h-full w-full cursor-zoom-in object-cover"
          />
        </div>
        {images.slice(1, 3).map((src, idx) => (
          <div key={idx} className="aspect-square overflow-hidden bg-slate-200">
            <img
              src={src}
              alt={`Ảnh ${idx + 2}`}
              onClick={() => onOpenImage(src)}
              className="h-full w-full cursor-zoom-in object-cover"
            />
          </div>
        ))}
      </div>
    );
  }

  // 4+ ảnh: lưới 2x2 vuông khít, ô cuối phủ lớp tối +N tràn kín ô ảnh
  const visible = images.slice(0, 4);
  const extraCount = count - 4;

  return (
    <div className="mt-2.5 grid grid-cols-2 gap-0.5 overflow-hidden bg-slate-100 md:mx-4 md:gap-1 md:rounded-xl">
      {visible.map((src, idx) => {
        const isLastWithMore = idx === 3 && extraCount > 0;
        return (
          <div
            key={idx}
            onClick={() => onOpenImage(src)}
            className="relative aspect-square cursor-zoom-in overflow-hidden bg-slate-200"
          >
            <img
              src={src}
              alt={`Ảnh ${idx + 1}`}
              className="h-full w-full object-cover transition-transform duration-200 hover:scale-[1.02]"
            />
            {isLastWithMore && (
              <div className="absolute inset-0 flex items-center justify-center bg-black/55">
                <span className="text-2xl font-bold text-white">
                  +{extraCount}
                </span>
              </div>
            )}
          </div>
        );
      })}
    </div>
  );
}

/* ============================================================================
 * 2. DẢI SẢN PHẨM GẮN THẺ TRƯỢT NGANG 1 HÀNG (không bị lẻ thẻ dòng 2)
 * ========================================================================== */
function TaggedProductsStrip({ products = [], onProductClick }) {
  if (!products || products.length === 0) return null;

  return (
    <div className="mt-3 px-3.5 md:px-4">
      <div className="mb-1.5 flex items-center gap-1.5 text-xs font-medium text-slate-500">
        <ShoppingBag className="h-3.5 w-3.5 text-blue-600" />
        <span>Sản phẩm được gắn thẻ ({products.length})</span>
      </div>

      <div className="flex flex-nowrap gap-2.5 overflow-x-auto pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        {products.map((product) => (
          <button
            key={product.id}
            type="button"
            onClick={() => onProductClick(product)}
            className="group flex w-[236px] sm:w-[260px] shrink-0 items-center gap-2.5 rounded-xl border border-slate-200 bg-slate-50/70 p-2 text-left transition-colors hover:border-blue-300 hover:bg-blue-50/40"
          >
            <img
              src={product.image}
              alt={product.name}
              className="h-12 w-12 shrink-0 rounded-lg border border-slate-100 bg-white object-contain p-0.5"
            />
            <div className="min-w-0 flex-1">
              <p className="truncate text-xs font-medium text-slate-800 group-hover:text-blue-700">
                {product.name}
              </p>
              <p className="mt-0.5 text-xs font-bold text-blue-600">
                {product.price}
              </p>
            </div>
            <ChevronRight className="h-4 w-4 shrink-0 text-slate-400 transition-transform group-hover:translate-x-0.5 group-hover:text-blue-600" />
          </button>
        ))}
      </div>
    </div>
  );
}

/* ============================================================================
 * 3. THẺ BÀI VIẾT (Mobile Full-Bleed tràn viền / Desktop Card bo góc)
 * ========================================================================== */
function PostCard({
  post,
  onSelectReaction,
  onOpenComments,
  onShare,
  onProductClick,
  onOpenImage,
  onEditPost,
  onDeletePost,
}) {
  const [showReactionPicker, setShowReactionPicker] = useState(false);
  const [showPostMenu, setShowPostMenu] = useState(false);

  const totalReactions = Object.values(post.reactionsSummary || {}).reduce(
    (sum, n) => sum + n,
    0
  );
  const activeReactionObj = REACTIONS.find((r) => r.key === post.myReaction);
  const topEmojis = Object.entries(post.reactionsSummary || {})
    .filter(([, count]) => count > 0)
    .sort((a, b) => b[1] - a[1])
    .slice(0, 3)
    .map(([key]) => REACTIONS.find((r) => r.key === key)?.emoji)
    .filter(Boolean);

  return (
    <article className="bg-white border-y border-slate-200/80 md:rounded-2xl md:border md:shadow-xs">
      {/* Header bài viết */}
      <div className="flex items-start justify-between gap-3 px-3.5 pt-3.5 md:px-4 md:pt-4">
        <div className="flex items-center gap-2.5 min-w-0">
          <img
            src={post.author.avatar}
            alt={post.author.name}
            className="h-10 w-10 shrink-0 rounded-full border border-slate-100 bg-slate-100 object-cover"
          />
          <div className="min-w-0">
            <div className="flex items-center gap-1.5">
              <span className="truncate text-sm font-semibold text-slate-900">
                {post.author.name}
              </span>
              {post.author.isCurrentUser && (
                <span className="rounded-full bg-blue-50 px-2 py-0.5 text-[10px] font-semibold text-blue-600">
                  Bạn
                </span>
              )}
            </div>
            <p className="text-xs text-slate-500">
              {post.createdAt}
              {post.isEdited && " · Đã chỉnh sửa"}
            </p>
          </div>
        </div>

        {/* Menu ⋯ bài viết */}
        <div className="relative">
          <button
            type="button"
            onClick={() => setShowPostMenu((prev) => !prev)}
            className="rounded-full p-1.5 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-700"
            aria-label="Tùy chọn bài viết"
          >
            <MoreHorizontal className="h-5 w-5" />
          </button>

          {showPostMenu && (
            <div className="absolute right-0 top-9 z-20 w-40 rounded-xl border border-slate-200 bg-white p-1 shadow-lg">
              {post.author.isCurrentUser && (
                <>
                  <button
                    type="button"
                    onClick={() => {
                      setShowPostMenu(false);
                      onEditPost(post);
                    }}
                    className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
                  >
                    <Pencil className="h-3.5 w-3.5" />
                    Chỉnh sửa
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      setShowPostMenu(false);
                      onDeletePost(post.id);
                    }}
                    className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-xs font-medium text-red-600 hover:bg-red-50"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Xóa bài viết
                  </button>
                </>
              )}
            </div>
          )}
        </div>
      </div>

      {/* Nội dung chữ */}
      {post.content && (
        <p className="mt-2.5 whitespace-pre-line px-3.5 text-sm leading-relaxed text-slate-800 md:px-4">
          {post.content}
        </p>
      )}

      {/* Lưới ảnh object-cover */}
      <PostMediaGrid images={post.images} onOpenImage={onOpenImage} />

      {/* Dải sản phẩm gắn thẻ trượt ngang */}
      <TaggedProductsStrip
        products={post.taggedProducts}
        onProductClick={onProductClick}
      />

      {/* Dòng thống kê gọn (bỏ lặp ngoặc đơn rườm rà) */}
      {(totalReactions > 0 || post.commentsCount > 0 || post.sharesCount > 0) && (
        <div className="mt-3 flex items-center justify-between px-3.5 text-xs text-slate-500 md:px-4">
          <div className="flex items-center gap-1.5">
            {totalReactions > 0 && (
              <>
                <span className="flex -space-x-1">
                  {topEmojis.map((emoji, idx) => (
                    <span
                      key={idx}
                      className="flex h-4.5 w-4.5 items-center justify-center rounded-full bg-white text-xs ring-1 ring-white"
                    >
                      {emoji}
                    </span>
                  ))}
                </span>
                <span className="font-medium text-slate-600">
                  {totalReactions} cảm xúc
                </span>
              </>
            )}
          </div>

          <div className="flex items-center gap-3">
            {post.commentsCount > 0 && (
              <button
                type="button"
                onClick={() => onOpenComments(post)}
                className="hover:underline"
              >
                {post.commentsCount} bình luận
              </button>
            )}
            {post.sharesCount > 0 && (
              <span>{post.sharesCount} lượt chia sẻ</span>
            )}
          </div>
        </div>
      )}

      {/* Thanh hành động 3 cột đều — HẾT LỖI CHỒNG ICON TRÊN MOBILE */}
      <div className="mt-2.5 grid grid-cols-3 gap-1 border-t border-slate-100 px-2 py-1.5 md:px-3">
        {/* Cột 1: Thích / Cảm xúc (Popover nổi lên trên, không chen ngang nút Bình luận) */}
        <div
          className="relative"
          onMouseEnter={() => setShowReactionPicker(true)}
          onMouseLeave={() => setShowReactionPicker(false)}
        >
          {showReactionPicker && (
            <div className="absolute bottom-full left-0 z-30 mb-1.5 flex items-center gap-1 rounded-full border border-slate-200 bg-white px-2 py-1 shadow-lg">
              {REACTIONS.map((reaction) => (
                <button
                  key={reaction.key}
                  type="button"
                  title={reaction.label}
                  onClick={() => {
                    onSelectReaction(post.id, reaction.key);
                    setShowReactionPicker(false);
                  }}
                  className="flex h-8 w-8 items-center justify-center rounded-full text-lg transition-transform hover:scale-125 hover:bg-slate-100"
                >
                  {reaction.emoji}
                </button>
              ))}
            </div>
          )}

          <button
            type="button"
            onClick={() =>
              onSelectReaction(
                post.id,
                post.myReaction ? null : "LIKE"
              )
            }
            className={`flex w-full items-center justify-center gap-1.5 rounded-xl py-2 text-xs sm:text-sm font-medium transition-colors ${
              activeReactionObj
                ? `bg-blue-50/80 ${activeReactionObj.color}`
                : "text-slate-600 hover:bg-slate-100"
            }`}
          >
            {activeReactionObj ? (
              <>
                <span className="text-base leading-none">
                  {activeReactionObj.emoji}
                </span>
                <span className="truncate">{activeReactionObj.label}</span>
              </>
            ) : (
              <>
                <ThumbsUp className="h-4 w-4 shrink-0" />
                <span>Thích</span>
              </>
            )}
          </button>
        </div>

        {/* Cột 2: Bình luận */}
        <button
          type="button"
          onClick={() => onOpenComments(post)}
          className="flex w-full items-center justify-center gap-1.5 rounded-xl py-2 text-xs sm:text-sm font-medium text-slate-600 transition-colors hover:bg-slate-100"
        >
          <MessageCircle className="h-4 w-4 shrink-0" />
          <span>Bình luận</span>
        </button>

        {/* Cột 3: Chia sẻ */}
        <button
          type="button"
          onClick={() => onShare(post)}
          className="flex w-full items-center justify-center gap-1.5 rounded-xl py-2 text-xs sm:text-sm font-medium text-slate-600 transition-colors hover:bg-slate-100"
        >
          <Share2 className="h-4 w-4 shrink-0" />
          <span>Chia sẻ</span>
        </button>
      </div>
    </article>
  );
}

/* ============================================================================
 * 4. ITEM BÌNH LUẬN SIÊU GỌN (1 dòng thao tác — giấu Sửa/Xóa vào menu ⋯)
 * ========================================================================== */
function CommentRow({
  comment,
  isReply = false,
  onReply,
  onReact,
  onEdit,
  onDelete,
  onOpenImage,
}) {
  const [menuOpen, setMenuOpen] = useState(false);
  const [pickerOpen, setPickerOpen] = useState(false);
  const [showReplies, setShowReplies] = useState(true);

  const activeReaction = REACTIONS.find((r) => r.key === comment.myReaction);

  return (
    <div className="space-y-2">
      <div className="group flex items-start gap-2.5">
        <img
          src={comment.authorAvatar}
          alt={comment.authorName}
          className={`${
            isReply ? "h-7 w-7" : "h-8 w-8"
          } shrink-0 rounded-full bg-slate-100 object-cover mt-0.5`}
        />

        <div className="min-w-0 flex-1">
          {/* Bong bóng + nút ⋯ ngang hàng */}
          <div className="flex items-center gap-1.5">
            <div className="relative max-w-full rounded-2xl bg-slate-100/90 px-3.5 py-2">
              <div className="flex items-baseline gap-2">
                <span className="text-xs font-semibold text-slate-900">
                  {comment.authorName}
                </span>
                <span className="text-[11px] text-slate-400">
                  {comment.createdAt}
                </span>
              </div>

              {comment.content && (
                <p className="mt-0.5 text-sm text-slate-800 break-words leading-snug">
                  {comment.content}
                </p>
              )}

              {comment.mediaUrl && (
                <img
                  src={comment.mediaUrl}
                  alt="Ảnh bình luận"
                  onClick={() => onOpenImage(comment.mediaUrl)}
                  className="mt-2 max-h-40 w-auto max-w-[220px] cursor-zoom-in rounded-xl border border-slate-200 object-cover"
                />
              )}

              {/* Badge tổng cảm xúc nổi gọn góc dưới phải bong bóng */}
              {comment.reactionsCount > 0 && (
                <span className="absolute -bottom-2 right-2 inline-flex items-center gap-0.5 rounded-full border border-slate-200 bg-white px-1.5 py-0.5 text-[11px] font-medium text-slate-600 shadow-xs">
                  <span>{comment.topReactionEmoji || "👍"}</span>
                  <span>{comment.reactionsCount}</span>
                </span>
              )}
            </div>

            {/* Menu ⋯ chứa Sửa & Xóa (gọn gàng, không làm rớt dòng thao tác) */}
            {comment.isOwner && (
              <div className="relative shrink-0">
                <button
                  type="button"
                  onClick={() => setMenuOpen((prev) => !prev)}
                  className="rounded-full p-1 text-slate-400 transition-opacity hover:bg-slate-100 hover:text-slate-700 md:opacity-0 md:group-hover:opacity-100"
                  aria-label="Tùy chọn bình luận"
                >
                  <MoreHorizontal className="h-4 w-4" />
                </button>

                {menuOpen && (
                  <div className="absolute right-0 top-7 z-20 w-32 rounded-xl border border-slate-200 bg-white p-1 shadow-lg">
                    <button
                      type="button"
                      onClick={() => {
                        setMenuOpen(false);
                        onEdit(comment);
                      }}
                      className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50"
                    >
                      <Pencil className="h-3.5 w-3.5" />
                      Sửa
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setMenuOpen(false);
                        onDelete(comment.id);
                      }}
                      className="flex w-full items-center gap-2 rounded-lg px-2.5 py-1.5 text-xs font-medium text-red-600 hover:bg-red-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      Xóa
                    </button>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* ĐÚNG 1 DÒNG THAO TÁC DUY NHẤT */}
          <div className="mt-1.5 flex items-center gap-4 pl-2 text-xs text-slate-500">
            <div
              className="relative"
              onMouseEnter={() => setPickerOpen(true)}
              onMouseLeave={() => setPickerOpen(false)}
            >
              {pickerOpen && (
                <div className="absolute bottom-full left-0 z-30 mb-1 flex items-center gap-0.5 rounded-full border border-slate-200 bg-white px-1.5 py-0.5 shadow-md">
                  {REACTIONS.map((r) => (
                    <button
                      key={r.key}
                      type="button"
                      onClick={() => {
                        onReact(comment.id, r.key);
                        setPickerOpen(false);
                      }}
                      className="flex h-7 w-7 items-center justify-center rounded-full text-sm transition-transform hover:scale-125"
                    >
                      {r.emoji}
                    </button>
                  ))}
                </div>
              )}

              <button
                type="button"
                onClick={() =>
                  onReact(comment.id, comment.myReaction ? null : "LIKE")
                }
                className={`font-semibold transition-colors ${
                  activeReaction
                    ? activeReaction.color
                    : "hover:text-blue-600"
                }`}
              >
                {activeReaction ? activeReaction.label : "Thích"}
              </button>
            </div>

            <button
              type="button"
              onClick={() => onReply(comment)}
              className="font-semibold hover:text-blue-600 transition-colors"
            >
              Trả lời
            </button>
          </div>
        </div>
      </div>

      {/* Phản hồi lồng nhau */}
      {!isReply && comment.replies?.length > 0 && (
        <div className="ml-9 border-l-2 border-slate-200/80 pl-3 space-y-2.5">
          {showReplies ? (
            <>
              {comment.replies.map((reply) => (
                <CommentRow
                  key={reply.id}
                  comment={reply}
                  isReply
                  onReply={() => onReply(comment)}
                  onReact={onReact}
                  onEdit={onEdit}
                  onDelete={onDelete}
                  onOpenImage={onOpenImage}
                />
              ))}
              <button
                type="button"
                onClick={() => setShowReplies(false)}
                className="text-xs font-medium text-slate-500 hover:text-slate-700"
              >
                Thu gọn phản hồi
              </button>
            </>
          ) : (
            <button
              type="button"
              onClick={() => setShowReplies(true)}
              className="inline-flex items-center gap-1 text-xs font-semibold text-blue-600 hover:underline"
            >
              <CornerDownRight className="h-3.5 w-3.5" />
              Xem {comment.replies.length} phản hồi
            </button>
          )}
        </div>
      )}
    </div>
  );
}

/* ============================================================================
 * 5. COMPONENT CHÍNH: BẢNG TIN + CHI TIẾT BÀI VIẾT (MẪU 3)
 * ========================================================================== */
export default function SmartShopFeedSample3({
  posts = MOCK_POSTS,
  currentUser = {
    name: "Mai Văn Hợp",
    avatar: "https://api.dicebear.com/9.x/avataaars/svg?seed=Hop",
  },
  activeTab = "featured", // "featured" | "latest" | "mine"
  onTabChange = () => {},
  onOpenCreatePostModal = () => {},
  onNavigateProducts = () => {},
  onProductClick = () => {},
  onSelectReaction = () => {},
  onSubmitComment = () => {},
  onReactComment = () => {},
  onEditComment = () => {},
  onDeleteComment = () => {},
  onEditPost = () => {},
  onDeletePost = () => {},
  onSharePost = () => {},
}) {
  const [selectedPost, setSelectedPost] = useState(null);
  const [commentText, setCommentText] = useState("");
  const [replyingTo, setReplyingTo] = useState(null);
  const [lightboxImage, setLightboxImage] = useState(null);
  const textareaRef = useRef(null);

  const handleTextareaChange = (e) => {
    setCommentText(e.target.value);
    const el = e.target;
    el.style.height = "auto";
    el.style.height = `${Math.min(el.scrollHeight, 108)}px`;
  };

  const handleSendComment = (e) => {
    e.preventDefault();
    const trimmed = commentText.trim();
    if (!trimmed || !selectedPost) return;
    onSubmitComment({
      postId: selectedPost.id,
      content: trimmed,
      parentId: replyingTo?.id || null,
    });
    setCommentText("");
    setReplyingTo(null);
    if (textareaRef.current) {
      textareaRef.current.style.height = "auto";
    }
  };

  // --- CHẾ ĐỘ XEM CHI TIẾT BÀI VIẾT & BÌNH LUẬN ---
  if (selectedPost) {
    return (
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 md:bg-slate-50 pb-20 md:pb-8">
        <div className="mx-auto max-w-[680px] md:px-4 md:pt-4">
          {/* Header quay lại */}
          <div className="sticky top-0 z-20 flex items-center gap-2 border-b border-slate-200 bg-white/95 px-3.5 py-2.5 backdrop-blur-xs md:static md:mb-3 md:border-0 md:bg-transparent md:px-0 md:py-0">
            <button
              type="button"
              onClick={() => {
                setSelectedPost(null);
                setReplyingTo(null);
              }}
              className="inline-flex items-center gap-1.5 rounded-lg px-2 py-1 text-sm font-medium text-slate-600 transition-colors hover:bg-slate-200/70 hover:text-slate-900"
            >
              <ArrowLeft className="h-4 w-4" />
              Quay lại bảng tin
            </button>
          </div>

          {/* Bài viết gốc */}
          <PostCard
            post={selectedPost}
            onSelectReaction={onSelectReaction}
            onOpenComments={() => textareaRef.current?.focus()}
            onShare={onSharePost}
            onProductClick={onProductClick}
            onOpenImage={setLightboxImage}
            onEditPost={onEditPost}
            onDeletePost={onDeletePost}
          />

          {/* Khối danh sách bình luận */}
          <section className="mt-2 bg-white border-y border-slate-200/80 md:mt-4 md:rounded-2xl md:border md:shadow-xs">
            <div className="flex items-center gap-2 border-b border-slate-100 px-3.5 py-3 md:px-4">
              <MessageCircle className="h-4 w-4 text-blue-600" />
              <h2 className="text-sm font-semibold text-slate-900">
                Bình luận ({selectedPost.commentsCount})
              </h2>
            </div>

            <div className="space-y-4 px-3.5 py-4 md:px-4">
              {selectedPost.comments?.length === 0 ? (
                <p className="py-6 text-center text-sm text-slate-400">
                  Chưa có bình luận nào. Hãy chia sẻ cảm nhận đầu tiên!
                </p>
              ) : (
                selectedPost.comments.map((comment) => (
                  <CommentRow
                    key={comment.id}
                    comment={comment}
                    onReply={(c) => {
                      setReplyingTo(c);
                      textareaRef.current?.focus();
                    }}
                    onReact={onReactComment}
                    onEdit={onEditComment}
                    onDelete={onDeleteComment}
                    onOpenImage={setLightboxImage}
                  />
                ))
              )}
            </div>
          </section>
        </div>

        {/* THANH VIẾT BÌNH LUẬN CỐ ĐỊNH ĐÁY TRÊN MOBILE & GỌN 1 HÀNG */}
        <div className="fixed inset-x-0 bottom-0 z-30 border-t border-slate-200 bg-white px-3 py-2.5 shadow-[0_-4px_16px_rgba(15,23,42,0.06)] md:sticky md:bottom-0 md:mx-auto md:mt-4 md:max-w-[680px] md:rounded-2xl md:border md:shadow-sm">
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

          <form onSubmit={handleSendComment} className="flex items-end gap-2">
            <button
              type="button"
              title="Đính kèm ảnh hoặc video"
              className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-slate-200 text-slate-500 transition-colors hover:border-blue-300 hover:bg-blue-50 hover:text-blue-600"
            >
              <ImagePlus className="h-4 w-4" />
            </button>

            <div className="relative flex-1 rounded-2xl border border-slate-200 bg-slate-50 px-3 py-1.5 focus-within:border-blue-500 focus-within:bg-white focus-within:ring-2 focus-within:ring-blue-500/15">
              <textarea
                ref={textareaRef}
                rows={1}
                maxLength={2000}
                value={commentText}
                onChange={handleTextareaChange}
                placeholder="Viết bình luận..."
                className="block max-h-[108px] w-full resize-none bg-transparent text-sm text-slate-800 placeholder:text-slate-400 focus:outline-none leading-5"
              />
              {commentText.length > 0 && (
                <div className="mt-0.5 text-right text-[10px] text-slate-400">
                  {commentText.length}/2000
                </div>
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

        {/* Lightbox phóng to ảnh */}
        {lightboxImage && (
          <div
            onClick={() => setLightboxImage(null)}
            className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-4"
          >
            <button
              type="button"
              onClick={() => setLightboxImage(null)}
              className="absolute right-4 top-4 rounded-full bg-white/15 p-2 text-white hover:bg-white/25"
            >
              <X className="h-5 w-5" />
            </button>
            <img
              src={lightboxImage}
              alt="Xem ảnh lớn"
              onClick={(e) => e.stopPropagation()}
              className="max-h-[88dvh] max-w-[94vw] rounded-xl object-contain"
            />
          </div>
        )}
      </div>
    );
  }

  // --- CHẾ ĐỘ BẢNG TIN CHÍNH (MOBILE FULL-BLEED / DESKTOP 2 CỘT) ---
  return (
    <div className="min-h-[calc(100dvh-56px)] bg-slate-100 md:bg-slate-50">
      <div className="mx-auto max-w-[980px] md:px-4 md:py-5 lg:grid lg:grid-cols-[minmax(0,1fr)_280px] lg:items-start lg:gap-5">
        {/* CỘT CHÍNH (FEED) */}
        <main className="min-w-0 space-y-2 md:space-y-4">
          {/* 1. QUICK COMPOSER (Thay hộp tiêu đề 2 dòng nặng nề) */}
          <section className="bg-white border-b border-slate-200/80 px-3.5 py-3 md:rounded-2xl md:border md:p-4 md:shadow-xs">
            <div className="flex items-center gap-2.5">
              <img
                src={currentUser.avatar}
                alt={currentUser.name}
                className="h-9 w-9 shrink-0 rounded-full bg-slate-100 object-cover"
              />
              <button
                type="button"
                onClick={() => onOpenCreatePostModal("text")}
                className="flex-1 rounded-full bg-slate-100 px-4 py-2 text-left text-sm text-slate-500 transition-colors hover:bg-slate-200/70"
              >
                Chia sẻ đánh giá hoặc sản phẩm hay...
              </button>
            </div>

            <div className="mt-3 flex items-center justify-between border-t border-slate-100 pt-2.5">
              <div className="flex items-center gap-1 sm:gap-2">
                <button
                  type="button"
                  onClick={() => onOpenCreatePostModal("image")}
                  className="inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-100"
                >
                  <ImageIcon className="h-4 w-4 text-emerald-600" />
                  Ảnh
                </button>
                <button
                  type="button"
                  onClick={() => onOpenCreatePostModal("product")}
                  className="inline-flex items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-medium text-slate-600 transition-colors hover:bg-slate-100"
                >
                  <Tag className="h-4 w-4 text-blue-600" />
                  Gắn sản phẩm
                </button>
              </div>

              <button
                type="button"
                onClick={() => onOpenCreatePostModal("text")}
                className="rounded-xl bg-blue-600 px-4 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-blue-700"
              >
                Đăng bài
              </button>
            </div>
          </section>

          {/* 2. THANH TAB LỌC PILL GỌN (cuộn ngang 1 dòng trên màn hẹp) */}
          <div className="flex items-center gap-2 overflow-x-auto bg-white px-3.5 py-2.5 border-y border-slate-200/80 md:border-0 md:bg-transparent md:px-0 md:py-0 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
            {[
              { key: "featured", label: "Nổi bật", icon: Flame },
              { key: "latest", label: "Mới nhất", icon: Clock },
              { key: "mine", label: "Bài viết của tôi", icon: User },
            ].map(({ key, label, icon: Icon }) => {
              const active = activeTab === key;
              return (
                <button
                  key={key}
                  type="button"
                  onClick={() => onTabChange(key)}
                  className={`inline-flex shrink-0 items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-semibold transition-all ${
                    active
                      ? "bg-blue-600 text-white shadow-xs"
                      : "border border-slate-200 bg-white text-slate-600 hover:bg-slate-100"
                  }`}
                >
                  <Icon className="h-3.5 w-3.5" />
                  {label}
                </button>
              );
            })}
          </div>

          {/* 3. DANH SÁCH BÀI VIẾT */}
          <div className="space-y-2 md:space-y-4">
            {posts.map((post) => (
              <PostCard
                key={post.id}
                post={post}
                onSelectReaction={onSelectReaction}
                onOpenComments={(p) => setSelectedPost(p)}
                onShare={onSharePost}
                onProductClick={onProductClick}
                onOpenImage={setLightboxImage}
                onEditPost={onEditPost}
                onDeletePost={onDeletePost}
              />
            ))}
          </div>
        </main>

        {/* CỘT PHẢI STICKY TRÊN DESKTOP (ẩn trên Mobile) */}
        <aside className="hidden lg:block sticky top-20 space-y-4">
          <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-xs">
            <div className="flex items-center gap-2">
              <Sparkles className="h-4 w-4 text-blue-600" />
              <h2 className="text-sm font-bold text-slate-900">
                Cộng đồng SmartShop
              </h2>
            </div>
            <p className="mt-2 text-xs leading-relaxed text-slate-500">
              Nơi người mua và người bán chia sẻ trải nghiệm sản phẩm thực tế,
              mẹo mua sắm và đánh giá chân thực.
            </p>

            <div className="mt-4 space-y-2">
              <button
                type="button"
                onClick={() => onTabChange("mine")}
                className="flex w-full items-center gap-2 rounded-xl border border-slate-200 bg-slate-50/70 px-3 py-2 text-xs font-medium text-slate-700 transition-colors hover:border-blue-200 hover:bg-blue-50/50 hover:text-blue-700"
              >
                <FileText className="h-4 w-4 text-blue-600" />
                Bài viết của tôi
              </button>
              <button
                type="button"
                onClick={onNavigateProducts}
                className="flex w-full items-center gap-2 rounded-xl border border-slate-200 bg-slate-50/70 px-3 py-2 text-xs font-medium text-slate-700 transition-colors hover:border-blue-200 hover:bg-blue-50/50 hover:text-blue-700"
              >
                <ShoppingBag className="h-4 w-4 text-blue-600" />
                Khám phá sản phẩm
              </button>
            </div>
          </div>
        </aside>
      </div>

      {/* Lightbox phóng to ảnh */}
      {lightboxImage && (
        <div
          onClick={() => setLightboxImage(null)}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-4"
        >
          <button
            type="button"
            onClick={() => setLightboxImage(null)}
            className="absolute right-4 top-4 rounded-full bg-white/15 p-2 text-white hover:bg-white/25"
          >
            <X className="h-5 w-5" />
          </button>
          <img
            src={lightboxImage}
            alt="Xem ảnh lớn"
            onClick={(e) => e.stopPropagation()}
            className="max-h-[88dvh] max-w-[94vw] rounded-xl object-contain"
          />
        </div>
      )}
    </div>
  );
}
