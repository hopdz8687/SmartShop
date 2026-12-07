import React, { useState, useMemo } from "react";
import {
  ClipboardList,
  Search,
  X,
  Store,
  Truck,
  Copy,
  Check,
  ChevronDown,
  ChevronUp,
  CreditCard,
  Layers,
  PackageOpen,
  RotateCcw,
} from "lucide-react";

/**
 * UI REFERENCE — Đơn mua của tôi (Mẫu 1: Shopee-Style Tối Giản — Tông SmartShop)
 * ---------------------------------------------------------------------------
 * File mẫu giao diện chuẩn responsive (Desktop + Mobile Full-Bleed) để làm
 * blueprint refactor cho trang `/orders` của dự án SmartShop.
 *
 * Điểm cốt lõi cần bám sát khi tích hợp:
 * 1. Đồng bộ đúng 7 tab trạng thái của SmartShop (Tất cả, Chờ xác nhận,
 *    Chờ lấy hàng, Đang giao, Đã giao, Đã hủy, Trả hàng/Hoàn tiền) + bộ đếm.
 * 2. Đầu trang thu gọn 1 dòng, ghim thanh 7 tab (`sticky top-14`), ô tìm kiếm
 *    đơn gọn ngay bên dưới.
 * 3. Thẻ đơn hàng chuẩn Shopee 3 tầng sạch sẽ:
 *    - Tầng 1 (1 dòng): Icon + Tên shop (+ pill Cùng đơn N shop) | Chữ trạng thái màu nổi.
 *      (Ẩn mã SO- / ORD- / ngày đặt khỏi đầu thẻ để tránh rối mắt).
 *    - Tầng 2 (Sản phẩm): Ảnh vuông | Tên + Phân loại & xN + Giá căn phải (không lặp giá).
 *    - Dải phụ mỏng (không đóng khung viền lồng): chỉ hiện khi Đang giao (ĐVVC + mã vận đơn
 *      + Copy) hoặc VNPay chờ thanh toán; ẩn hoàn toàn trên đơn Đã hủy.
 *    - Tầng 3 (Chân thẻ 2 dòng):
 *      + Dòng 1: `COD · 7/12/26` mờ bên trái | `Tổng số tiền (N sản phẩm): ...` căn phải.
 *      + Dòng 2: Các nút hành động căn phải theo trạng thái (chỉ gắn nút có luồng thật).
 * 4. Mobile (< md): Tràn viền 100% (Full-Bleed), phân tách các đơn bằng `bg-slate-100 space-y-2`.
 */

const ORDER_TABS = [
  { key: "ALL", label: "Tất cả" },
  { key: "PENDING", label: "Chờ xác nhận" },
  { key: "AWAITING_PICKUP", label: "Chờ lấy hàng" },
  { key: "SHIPPED", label: "Đang giao" },
  { key: "DELIVERED", label: "Đã giao" },
  { key: "CANCELLED", label: "Đã hủy" },
  { key: "RETURN_REFUND", label: "Trả hàng/Hoàn tiền" },
];

const STATUS_STYLE_MAP = {
  PENDING: {
    label: "Chờ xác nhận",
    textClass: "text-amber-600",
  },
  AWAITING_PICKUP: {
    label: "Đang xử lý",
    textClass: "text-blue-600",
  },
  SHIPPED: {
    label: "Đang giao hàng",
    textClass: "text-blue-600",
  },
  DELIVERED: {
    label: "Hoàn thành",
    textClass: "text-emerald-600",
  },
  CANCELLED: {
    label: "Đã hủy",
    textClass: "text-rose-600",
  },
  RETURN_REFUND: {
    label: "Đã hoàn tiền",
    textClass: "text-rose-600",
  },
};

const formatVND = (amount) =>
  `${new Intl.NumberFormat("vi-VN").format(amount || 0)} ₫`;

// Dữ liệu minh họa cấu trúc (thay bằng dữ liệu API thật của SmartShop)
const MOCK_ORDERS = [
  {
    id: "so-1",
    shopOrderCode: "SO-EEAA6858821E",
    parentOrderCode: "ORD-64197B8A9149",
    shopName: "Dương Dung Official Store",
    statusGroup: "PENDING",
    statusLabel: "Chờ xác nhận",
    createdAtShort: "7/12/26",
    paymentMethod: "COD",
    paymentStatus: "UNPAID",
    groupShopCount: 1,
    carrierName: null,
    trackingCode: null,
    totalAmount: 17025000,
    totalQuantity: 1,
    canCancel: true,
    canPayNow: false,
    items: [
      {
        id: "item-1",
        name: "Điện thoại Samsung Galaxy S25 Ultra 5G",
        variant: "Đen 12-256",
        quantity: 1,
        unitPrice: 17000000,
        lineTotal: 17000000,
        image:
          "https://images.unsplash.com/photo-1610945415295-d9bbf067e59c?auto=format&fit=crop&w=200&q=80",
      },
    ],
  },
  {
    id: "so-2",
    shopOrderCode: "SO-6DA398DFA800",
    parentOrderCode: "ORD-708FDED3E9AD",
    shopName: "LinhCenter Official Store",
    statusGroup: "AWAITING_PICKUP",
    statusLabel: "Đang xử lý",
    createdAtShort: "6/12/26",
    paymentMethod: "VNPAY",
    paymentStatus: "PENDING",
    groupShopCount: 2,
    carrierName: null,
    trackingCode: null,
    totalAmount: 41875000,
    totalQuantity: 3,
    canCancel: false,
    canPayNow: true,
    items: [
      {
        id: "item-2",
        name: "Điện thoại Vivo X200 Pro Mini",
        variant: "Hồng 12-256GB",
        quantity: 3,
        unitPrice: 13950000,
        lineTotal: 41850000,
        image:
          "https://images.unsplash.com/photo-1598327105666-5b89351aff97?auto=format&fit=crop&w=200&q=80",
      },
    ],
  },
  {
    id: "so-3",
    shopOrderCode: "SO-E11544605FF4",
    parentOrderCode: "ORD-AA069D05F4AD",
    shopName: "LinhCenter Official Store",
    statusGroup: "SHIPPED",
    statusLabel: "Đang giao hàng",
    createdAtShort: "7/12/26",
    paymentMethod: "COD",
    paymentStatus: "UNPAID",
    groupShopCount: 1,
    carrierName: "Giao Hàng Nhanh",
    trackingCode: "GHN1234566",
    totalAmount: 13975000,
    totalQuantity: 1,
    canCancel: false,
    canPayNow: false,
    items: [
      {
        id: "item-3",
        name: "Điện thoại Vivo X200 Pro Mini",
        variant: "Hồng 12-256GB",
        quantity: 1,
        unitPrice: 13950000,
        lineTotal: 13950000,
        image:
          "https://images.unsplash.com/photo-1598327105666-5b89351aff97?auto=format&fit=crop&w=200&q=80",
      },
    ],
  },
  {
    id: "so-4",
    shopOrderCode: "SO-913F84FE583E",
    parentOrderCode: "ORD-595E92C45AF1",
    shopName: "HopCenter Technology",
    statusGroup: "CANCELLED",
    statusLabel: "Đã hủy",
    createdAtShort: "7/12/26",
    paymentMethod: "COD",
    paymentStatus: "CANCELLED",
    groupShopCount: 1,
    carrierName: null,
    trackingCode: null,
    totalAmount: 37724999,
    totalQuantity: 3,
    canCancel: false,
    canPayNow: false,
    items: [
      {
        id: "item-4a",
        name: "Điện thoại Samsung Galaxy S24 Ultra 5G",
        variant: "Đen 12-256",
        quantity: 1,
        unitPrice: 14999999,
        lineTotal: 14999999,
        image:
          "https://images.unsplash.com/photo-1610945415295-d9bbf067e59c?auto=format&fit=crop&w=200&q=80",
      },
      {
        id: "item-4b",
        name: "Điện thoại Vivo iQOO Z10 Turbo Plus (Dimensity 9400 Plus - Pin 8000mAh)",
        variant: "12-256 Trắng",
        quantity: 1,
        unitPrice: 11250000,
        lineTotal: 11250000,
        image:
          "https://images.unsplash.com/photo-1511707171634-5f897ff02aa9?auto=format&fit=crop&w=200&q=80",
      },
      {
        id: "item-4c",
        name: "Điện thoại Vivo iQOO Z11 Turbo (Snapdragon 8 Gen 5)",
        variant: "12-256 Xanh",
        quantity: 1,
        unitPrice: 11450000,
        lineTotal: 11450000,
        image:
          "https://images.unsplash.com/photo-1592899677977-9c10ca588bbd?auto=format&fit=crop&w=200&q=80",
      },
    ],
  },
];

/* ============================================================================
 * THẺ ĐƠN HÀNG 3 TẦNG CHUẨN SHOPEE (Mobile Full-Bleed / Desktop Card)
 * ========================================================================== */
function ShopeeStyleOrderCard({
  order,
  onViewDetail,
  onCancelOrder,
  onPayNow,
  onContactShop,
  onReorder,
  onReviewOrder,
}) {
  const [expanded, setExpanded] = useState(false);
  const [copiedTracking, setCopiedTracking] = useState(false);

  const statusMeta = STATUS_STYLE_MAP[order.statusGroup] || {
    label: order.statusLabel || "Đang xử lý",
    textClass: "text-slate-600",
  };

  const maxInitialItems = 2;
  const hasMoreItems = order.items.length > maxInitialItems;
  const visibleItems = expanded
    ? order.items
    : order.items.slice(0, maxInitialItems);
  const hiddenCount = order.items.length - maxInitialItems;

  const isShippedWithTracking =
    order.statusGroup === "SHIPPED" && Boolean(order.trackingCode);
  const isAwaitingVnpay =
    order.paymentMethod === "VNPAY" &&
    order.paymentStatus === "PENDING" &&
    order.statusGroup !== "CANCELLED";
  const isRefund = order.statusGroup === "RETURN_REFUND";
  const isCancelled = order.statusGroup === "CANCELLED";

  const handleCopyTracking = (e) => {
    e.stopPropagation();
    if (!order.trackingCode) return;
    navigator.clipboard?.writeText(order.trackingCode).catch(() => {});
    setCopiedTracking(true);
    setTimeout(() => setCopiedTracking(false), 1800);
  };

  return (
    <article className="bg-white border-y border-slate-200/80 md:rounded-2xl md:border md:border-slate-200 md:shadow-xs overflow-hidden">
      {/* TẦNG 1: ĐẦU THẺ ĐÚNG 1 DÒNG DUY NHẤT (Tên shop | Chữ trạng thái màu) */}
      <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-3.5 py-3 md:px-5">
        <div className="flex items-center gap-2 min-w-0">
          <Store className="h-4 w-4 shrink-0 text-slate-500" />
          <span className="truncate text-sm font-semibold text-slate-900">
            {order.shopName}
          </span>
          {order.groupShopCount > 1 && (
            <span className="hidden sm:inline-flex items-center gap-1 rounded-full bg-blue-50 px-2 py-0.5 text-[11px] font-medium text-blue-600 shrink-0">
              <Layers className="h-3 w-3" />
              Cùng đơn {order.groupShopCount} shop
            </span>
          )}
        </div>

        <span
          className={`shrink-0 text-xs sm:text-sm font-semibold ${statusMeta.textClass}`}
        >
          {order.statusLabel || statusMeta.label}
        </span>
      </div>

      {/* TẦNG 2: DANH SÁCH SẢN PHẨM CHUẨN SHOPEE (Bấm vào để xem chi tiết đơn) */}
      <div
        onClick={() => onViewDetail?.(order)}
        className="cursor-pointer divide-y divide-slate-100 px-3.5 md:px-5"
      >
        {visibleItems.map((item) => (
          <div key={item.id} className="flex items-start gap-3 py-3">
            <img
              src={item.image}
              alt={item.name}
              className="h-16 w-16 sm:h-[72px] sm:w-[72px] shrink-0 rounded-lg border border-slate-100 bg-slate-50 object-cover"
            />
            <div className="min-w-0 flex-1">
              {/* Dòng 1: Tên sản phẩm */}
              <h3 className="line-clamp-1 text-sm font-medium text-slate-900">
                {item.name}
              </h3>

              {/* Dòng 2: Phân loại (trái) & Số lượng xN (phải) */}
              <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-500">
                <span className="truncate">
                  {item.variant ? `Phân loại: ${item.variant}` : "Mặc định"}
                </span>
                <span className="shrink-0 font-medium text-slate-600 tabular-nums">
                  x{item.quantity}
                </span>
              </div>

              {/* Dòng 3: Giá căn phải — KHÔNG lặp giá bên dưới dòng phân loại */}
              <div className="mt-2 flex items-center justify-end gap-2">
                {item.quantity > 1 && item.unitPrice && (
                  <span className="text-[11px] text-slate-400 tabular-nums">
                    {formatVND(item.unitPrice)} / sp
                  </span>
                )}
                <span className="text-sm font-semibold text-slate-900 tabular-nums">
                  {formatVND(item.lineTotal ?? item.unitPrice * item.quantity)}
                </span>
              </div>
            </div>
          </div>
        ))}
      </div>

      {/* Nút mở rộng / thu gọn khi đơn có nhiều sản phẩm */}
      {hasMoreItems && (
        <button
          type="button"
          onClick={() => setExpanded((prev) => !prev)}
          className="flex w-full items-center justify-center gap-1 border-t border-slate-100 py-2 text-xs font-medium text-slate-500 transition-colors hover:bg-slate-50 hover:text-blue-600"
        >
          {expanded ? (
            <>
              Thu gọn
              <ChevronUp className="h-3.5 w-3.5" />
            </>
          ) : (
            <>
              Xem thêm {hiddenCount} sản phẩm
              <ChevronDown className="h-3.5 w-3.5" />
            </>
          )}
        </button>
      )}

      {/* DẢI PHỤ MỎNG (KHÔNG đóng khung viền lồng — chỉ hiện khi có thông tin hữu ích) */}
      {(isShippedWithTracking || isAwaitingVnpay) && (
        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 bg-slate-50/80 px-3.5 py-2 text-xs md:px-5">
          {isShippedWithTracking ? (
            <div className="flex items-center gap-2 text-slate-600 min-w-0">
              <Truck className="h-3.5 w-3.5 shrink-0 text-blue-600" />
              <span className="truncate font-medium text-slate-700">
                {order.carrierName || "Đơn vị vận chuyển"}
              </span>
              <span className="text-slate-300">·</span>
              <span className="font-mono text-slate-700">
                {order.trackingCode}
              </span>
              <button
                type="button"
                onClick={handleCopyTracking}
                className="inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[11px] font-medium text-blue-600 hover:bg-blue-50"
                title="Sao chép mã vận đơn"
              >
                {copiedTracking ? (
                  <>
                    <Check className="h-3 w-3 text-emerald-600" />
                    <span className="text-emerald-600">Đã chép</span>
                  </>
                ) : (
                  <Copy className="h-3 w-3" />
                )}
              </button>
            </div>
          ) : (
            <div className="flex items-center gap-1.5 text-amber-700">
              <CreditCard className="h-3.5 w-3.5 shrink-0" />
              <span>Đơn VNPay đang chờ hoàn tất thanh toán</span>
            </div>
          )}
        </div>
      )}

      {/* TẦNG 3: CHÂN THẺ 2 DÒNG CĂN PHẢI CHUẨN SHOPEE */}
      <div className="border-t border-slate-100 bg-white px-3.5 py-3 md:px-5">
        {/* Dòng 1: Phương thức + ngày đặt gọn bên trái | Tổng tiền thẳng cột giá bên phải */}
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <span className="text-xs text-slate-400">
            {order.paymentMethod}
            {order.createdAtShort ? ` · ${order.createdAtShort}` : ""}
          </span>

          <div className="ml-auto flex items-baseline gap-1.5 text-right">
            <span className="text-xs sm:text-sm text-slate-600">
              {isRefund
                ? "Số tiền hoàn:"
                : `Tổng số tiền (${order.totalQuantity} sản phẩm):`}
            </span>
            <span className="text-base font-bold text-blue-600 tabular-nums">
              {formatVND(order.totalAmount)}
            </span>
          </div>
        </div>

        {/* Dòng 2: Hàng nút hành động căn sát phải (chỉ render nút khi có handler thật) */}
        <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
          {order.canCancel && onCancelOrder && (
            <button
              type="button"
              onClick={() => onCancelOrder(order)}
              className="h-9 rounded-lg border border-rose-200 bg-white px-3.5 text-xs sm:text-sm font-medium text-rose-600 transition-colors hover:bg-rose-50"
            >
              Hủy đơn
            </button>
          )}

          {onContactShop && !isCancelled && !isRefund && (
            <button
              type="button"
              onClick={() => onContactShop(order)}
              className="h-9 rounded-lg border border-slate-300 bg-white px-3.5 text-xs sm:text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50"
            >
              Liên hệ Shop
            </button>
          )}

          {order.canPayNow && onPayNow && (
            <button
              type="button"
              onClick={() => onPayNow(order)}
              className="h-9 rounded-lg bg-blue-600 px-4 text-xs sm:text-sm font-semibold text-white transition-colors hover:bg-blue-700"
            >
              Thanh toán ngay
            </button>
          )}

          {order.statusGroup === "DELIVERED" && onReviewOrder && (
            <button
              type="button"
              onClick={() => onReviewOrder(order)}
              className="h-9 rounded-lg border border-blue-600 bg-white px-4 text-xs sm:text-sm font-semibold text-blue-600 transition-colors hover:bg-blue-50"
            >
              Đánh giá
            </button>
          )}

          {(order.statusGroup === "DELIVERED" || isCancelled) && onReorder && (
            <button
              type="button"
              onClick={() => onReorder(order)}
              className="h-9 rounded-lg bg-blue-600 px-4 text-xs sm:text-sm font-semibold text-white transition-colors hover:bg-blue-700"
            >
              Mua lại
            </button>
          )}

          <button
            type="button"
            onClick={() => onViewDetail?.(order)}
            className="h-9 rounded-lg border border-slate-300 bg-white px-3.5 text-xs sm:text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50"
          >
            {isCancelled ? "Xem chi tiết đơn hủy" : "Xem chi tiết"}
          </button>
        </div>
      </div>
    </article>
  );
}

/* ============================================================================
 * COMPONENT CHÍNH: TRANG ĐƠN MUA CỦA TÔI (MẪU 1)
 * ========================================================================== */
export default function SmartShopOrdersSample1({
  orders = MOCK_ORDERS,
  activeStatusGroup = "ALL",
  tabCounts = null, // { ALL: 23, PENDING: 1, ... } từ API thật
  searchQuery: controlledSearch,
  onStatusGroupChange,
  onSearchChange,
  onViewDetail = () => {},
  onCancelOrder,
  onPayNow,
  onContactShop,
  onReorder,
  onReviewOrder,
}) {
  const [internalTab, setInternalTab] = useState(activeStatusGroup);
  const [internalSearch, setInternalSearch] = useState("");

  const currentTab = onStatusGroupChange ? activeStatusGroup : internalTab;
  const searchValue =
    controlledSearch !== undefined ? controlledSearch : internalSearch;

  const handleSelectTab = (key) => {
    if (onStatusGroupChange) onStatusGroupChange(key);
    else setInternalTab(key);
  };

  const handleSearchInput = (val) => {
    if (onSearchChange) onSearchChange(val);
    else setInternalSearch(val);
  };

  // Tự tính số đếm từng tab nếu chưa truyền tabCounts từ API
  const computedCounts = useMemo(() => {
    if (tabCounts) return tabCounts;
    const map = { ALL: orders.length };
    for (const tab of ORDER_TABS) {
      if (tab.key !== "ALL") {
        map[tab.key] = orders.filter((o) => o.statusGroup === tab.key).length;
      }
    }
    return map;
  }, [orders, tabCounts]);

  // Lọc theo tab và từ khóa tìm kiếm (tên shop, mã SO-/ORD-, mã vận đơn, tên sản phẩm)
  const filteredOrders = useMemo(() => {
    const q = searchValue.trim().toLowerCase();
    return orders.filter((order) => {
      const matchTab =
        currentTab === "ALL" || order.statusGroup === currentTab;
      if (!matchTab) return false;
      if (!q) return true;
      const matchShop = order.shopName?.toLowerCase().includes(q);
      const matchShopCode = order.shopOrderCode?.toLowerCase().includes(q);
      const matchParentCode = order.parentOrderCode?.toLowerCase().includes(q);
      const matchTracking = order.trackingCode?.toLowerCase().includes(q);
      const matchProduct = order.items?.some((it) =>
        it.name?.toLowerCase().includes(q)
      );
      return (
        matchShop ||
        matchShopCode ||
        matchParentCode ||
        matchTracking ||
        matchProduct
      );
    });
  }, [orders, currentTab, searchValue]);

  return (
    <div className="min-h-[calc(100dvh-56px)] bg-slate-100 md:bg-slate-50 pb-10">
      {/* ĐẦU TRANG GỌN 1 DÒNG + THANH 7 TAB DÍNH SÁT MÉP TRÊN */}
      <div className="sticky top-14 z-20 border-b border-slate-200 bg-white">
        <div className="mx-auto max-w-[880px]">
          {/* Tiêu đề mảnh gọn 1 dòng */}
          <div className="flex items-center justify-between px-3.5 pt-3 pb-1 md:px-4 md:pt-4">
            <div className="flex items-center gap-2">
              <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-blue-50 text-blue-600">
                <ClipboardList className="h-4 w-4" />
              </div>
              <h1 className="text-base sm:text-lg font-bold text-slate-900">
                Đơn mua của tôi
              </h1>
            </div>
          </div>

          {/* 7 Tab trạng thái cuộn ngang mượt trên Mobile */}
          <nav
            aria-label="Lọc trạng thái đơn hàng"
            className="flex items-center overflow-x-auto px-2 md:px-4 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
          >
            {ORDER_TABS.map((tab) => {
              const isActive = currentTab === tab.key;
              const count = computedCounts[tab.key] || 0;
              return (
                <button
                  key={tab.key}
                  type="button"
                  onClick={() => handleSelectTab(tab.key)}
                  className={`relative flex shrink-0 items-center gap-1.5 px-3 py-3 text-xs sm:text-sm font-medium transition-colors ${
                    isActive
                      ? "text-blue-600 font-semibold"
                      : "text-slate-600 hover:text-slate-900"
                  }`}
                >
                  <span>{tab.label}</span>
                  {count > 0 && (
                    <span
                      className={`rounded-full px-1.5 py-0.2 text-[11px] tabular-nums ${
                        isActive
                          ? "bg-blue-50 text-blue-600 font-semibold"
                          : "bg-slate-100 text-slate-500"
                      }`}
                    >
                      {count}
                    </span>
                  )}
                  {isActive && (
                    <span className="absolute inset-x-2 bottom-0 h-0.5 rounded-full bg-blue-600" />
                  )}
                </button>
              );
            })}
          </nav>
        </div>
      </div>

      {/* NỘI DUNG CHÍNH: Ô TÌM KIẾM + DANH SÁCH THẺ ĐƠN */}
      <div className="mx-auto max-w-[880px] md:px-4 md:pt-4">
        {/* Ô tìm kiếm 1 dòng gọn gàng */}
        <div className="bg-white border-b border-slate-200/80 px-3.5 py-2.5 md:mb-4 md:border-0 md:bg-transparent md:p-0">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchValue}
              onChange={(e) => handleSearchInput(e.target.value)}
              placeholder="Tìm theo tên shop, mã đơn hoặc tên sản phẩm..."
              className="h-10 w-full rounded-xl border border-slate-200 bg-slate-100/80 md:bg-white pl-10 pr-9 text-sm text-slate-800 placeholder:text-slate-400 transition-colors focus:border-blue-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/15"
            />
            {searchValue && (
              <button
                type="button"
                onClick={() => handleSearchInput("")}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-full p-1 text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
                aria-label="Xóa từ khóa tìm kiếm"
              >
                <X className="h-3.5 w-3.5" />
              </button>
            )}
          </div>
        </div>

        {/* Danh sách đơn hàng */}
        {filteredOrders.length === 0 ? (
          <div className="mt-2 flex flex-col items-center justify-center bg-white py-14 px-4 text-center border-y border-slate-200/80 md:mt-0 md:rounded-2xl md:border">
            <div className="flex h-12 w-12 items-center justify-center rounded-full bg-slate-100 text-slate-400">
              <PackageOpen className="h-6 w-6" />
            </div>
            <p className="mt-3 text-sm font-semibold text-slate-800">
              Không tìm thấy đơn hàng nào
            </p>
            <p className="mt-1 text-xs text-slate-500">
              {searchValue
                ? "Thử đổi từ khóa tìm kiếm hoặc chuyển sang tab Tất cả."
                : "Chưa có đơn hàng nào ở trạng thái này."}
            </p>
            {(searchValue || currentTab !== "ALL") && (
              <button
                type="button"
                onClick={() => {
                  handleSearchInput("");
                  handleSelectTab("ALL");
                }}
                className="mt-4 inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Xem tất cả đơn hàng
              </button>
            )}
          </div>
        ) : (
          <div className="mt-2 space-y-2 md:mt-0 md:space-y-3.5">
            {filteredOrders.map((order) => (
              <ShopeeStyleOrderCard
                key={order.id}
                order={order}
                onViewDetail={onViewDetail}
                onCancelOrder={onCancelOrder}
                onPayNow={onPayNow}
                onContactShop={onContactShop}
                onReorder={onReorder}
                onReviewOrder={onReviewOrder}
              />
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
