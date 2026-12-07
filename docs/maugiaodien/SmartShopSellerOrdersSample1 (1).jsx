import React, { useState, useMemo } from "react";
import {
  ClipboardList,
  Search,
  X,
  User,
  MapPin,
  Truck,
  Copy,
  Check,
  ChevronDown,
  ChevronUp,
  PackageOpen,
  RotateCcw,
  Package,
} from "lucide-react";

/**
 * UI REFERENCE — Quản lý đơn hàng cửa hàng (Mẫu 1: Shopee Seller Tối Giản)
 * ---------------------------------------------------------------------------
 * File mẫu giao diện chuẩn responsive (Desktop + Mobile Full-Bleed) để làm
 * blueprint refactor cho trang `/seller/orders` của dự án SmartShop,
 * đồng bộ tuyệt đối với trang Đơn mua `/orders` (Mẫu 1).
 *
 * Điểm cốt lõi cần bám sát khi tích hợp:
 * 1. Khung ngoài & độ rộng khớp 100% với `/orders`: `max-w-[880px] mx-auto`,
 *    đầu trang 1 dòng gọn, thanh 7 tab trạng thái dính (`sticky top-14`),
 *    ô tìm kiếm 1 dòng ngay bên dưới (tìm theo tên khách, SĐT, mã SO-/ORD-,
 *    mã vận đơn, tên sản phẩm).
 * 2. Thẻ đơn hàng 3 tầng chuẩn góc nhìn Người bán (Seller):
 *    - Tầng 1 (1 dòng): Mã đơn `SO-...` (nút Copy nhanh) + Tên khách & SĐT bên trái |
 *      Chữ trạng thái màu sắc nét (không đóng khung pill nặng) bên phải.
 *    - Tầng 2 (Thân thẻ): Danh sách sản phẩm (ảnh vuông, tên, phân loại & xN, giá căn phải;
 *      có fallback gọn nếu API danh sách chưa trả về mảng `items`) + 1 dòng địa chỉ
 *      giao hàng gọn gàng phía dưới.
 *    - Dải vận đơn mỏng (không khung viền lồng): chỉ hiện khi đang giao và có mã vận đơn.
 *    - Tầng 3 (Chân thẻ 2 dòng):
 *      + Dòng 1: Trạng thái đối soát tiền (`COD · Chưa thanh toán` / `Đã thanh toán` · ngày đặt)
 *        bên trái | `Tổng thu (N sản phẩm): ...` màu xanh dương đậm bên phải.
 *      + Dòng 2: Các nút thao tác căn sát phải (`Hủy / Từ chối`, `Xác nhận đơn`,
 *        `Bàn giao ĐVVC`, `Xem chi tiết`) — chỉ hiện nút có handler/API thật.
 * 3. Mobile (< md): Tràn viền 100% (Full-Bleed), phân tách các thẻ bằng `bg-slate-100 space-y-2`.
 */

const SELLER_ORDER_TABS = [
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
    label: "Chờ lấy hàng",
    textClass: "text-blue-600",
  },
  SHIPPED: {
    label: "Đang giao hàng",
    textClass: "text-blue-600",
  },
  DELIVERED: {
    label: "Đã giao hàng",
    textClass: "text-emerald-600",
  },
  CANCELLED: {
    label: "Đã hủy",
    textClass: "text-rose-600",
  },
  RETURN_REFUND: {
    label: "Trả hàng/Hoàn tiền",
    textClass: "text-orange-600",
  },
};

const PAYMENT_STATUS_LABEL = {
  PAID: { text: "Đã thanh toán", className: "text-emerald-600" },
  UNPAID: { text: "Chưa thanh toán", className: "text-amber-600" },
  PENDING: { text: "Chờ thanh toán", className: "text-amber-600" },
  CANCELLED: { text: "Đã hủy", className: "text-slate-400" },
  REFUNDED: { text: "Đã hoàn tiền", className: "text-slate-500" },
};

const formatVND = (amount) =>
  `${new Intl.NumberFormat("vi-VN").format(amount || 0)} ₫`;

// Dữ liệu minh họa cấu trúc (thay bằng dữ liệu API thật của SmartShop)
const MOCK_SELLER_ORDERS = [
  {
    id: "so-101",
    shopOrderCode: "SO-EEAA6858821E",
    parentOrderCode: "ORD-64197B8A9149",
    statusGroup: "PENDING",
    statusLabel: "Chờ xác nhận",
    createdAtShort: "18:22 7/12/26",
    paymentMethod: "COD",
    paymentStatus: "UNPAID",
    customerName: "Dương Dung",
    customerPhone: "0888502305",
    shippingAddress: "Thôn Đông Khê Trại, Mỹ Trung, Mỹ Lộc, Nam Định",
    carrierName: null,
    trackingCode: null,
    totalAmount: 17025000,
    totalQuantity: 1,
    canConfirm: true,
    canHandover: false,
    canCancel: true,
    items: [
      {
        id: "it-1",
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
    id: "so-102",
    shopOrderCode: "SO-6DA398DFA800",
    parentOrderCode: "ORD-708FDED3E9AD",
    statusGroup: "AWAITING_PICKUP",
    statusLabel: "Chờ lấy hàng",
    createdAtShort: "20:48 6/12/26",
    paymentMethod: "VNPAY",
    paymentStatus: "PAID",
    customerName: "Nguyễn Minh Anh",
    customerPhone: "0947275496",
    shippingAddress: "Số 42 Nguyễn Trãi, Thanh Xuân, Hà Nội",
    carrierName: null,
    trackingCode: null,
    totalAmount: 41875000,
    totalQuantity: 3,
    canConfirm: false,
    canHandover: true,
    canCancel: false,
    items: [
      {
        id: "it-2",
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
    id: "so-103",
    shopOrderCode: "SO-E11544605FF4",
    parentOrderCode: "ORD-AA069D05F4AD",
    statusGroup: "SHIPPED",
    statusLabel: "Đang giao hàng",
    createdAtShort: "18:21 7/12/26",
    paymentMethod: "COD",
    paymentStatus: "UNPAID",
    customerName: "Trần Quốc Bảo",
    customerPhone: "0912345678",
    shippingAddress: "Phường Đông Thành, TP. Ninh Bình, Ninh Bình",
    carrierName: "Giao Hàng Nhanh",
    trackingCode: "GHN1234566",
    totalAmount: 13975000,
    totalQuantity: 1,
    canConfirm: false,
    canHandover: false,
    canCancel: false,
    items: [
      {
        id: "it-3",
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
    id: "so-104",
    shopOrderCode: "SO-913F84FE583E",
    parentOrderCode: "ORD-595E92C45AF1",
    statusGroup: "CANCELLED",
    statusLabel: "Đã hủy",
    createdAtShort: "17:10 7/12/26",
    paymentMethod: "COD",
    paymentStatus: "CANCELLED",
    customerName: "Dương Dung",
    customerPhone: "0888502305",
    shippingAddress: "Thôn Đông Khê Trại, Mỹ Trung, Mỹ Lộc, Nam Định",
    carrierName: null,
    trackingCode: null,
    totalAmount: 37724999,
    totalQuantity: 3,
    canConfirm: false,
    canHandover: false,
    canCancel: false,
    items: [
      {
        id: "it-4a",
        name: "Điện thoại Samsung Galaxy S24 Ultra 5G",
        variant: "Đen 12-256",
        quantity: 1,
        unitPrice: 14999999,
        lineTotal: 14999999,
        image:
          "https://images.unsplash.com/photo-1610945415295-d9bbf067e59c?auto=format&fit=crop&w=200&q=80",
      },
      {
        id: "it-4b",
        name: "Điện thoại Vivo iQOO Z10 Turbo Plus (Dimensity 9400 Plus)",
        variant: "12-256 Trắng",
        quantity: 1,
        unitPrice: 11250000,
        lineTotal: 11250000,
        image:
          "https://images.unsplash.com/photo-1511707171634-5f897ff02aa9?auto=format&fit=crop&w=200&q=80",
      },
      {
        id: "it-4c",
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
 * THẺ ĐƠN HÀNG NGƯỜI BÁN 3 TẦNG (Mobile Full-Bleed / Desktop Card)
 * ========================================================================== */
function SellerOrderCard({
  order,
  onViewDetail,
  onConfirmOrder,
  onHandoverOrder,
  onCancelOrder,
}) {
  const [expanded, setExpanded] = useState(false);
  const [copiedKey, setCopiedKey] = useState(null); // "code" | "tracking" | null

  const statusMeta = STATUS_STYLE_MAP[order.statusGroup] || {
    label: order.statusLabel || "Đang xử lý",
    textClass: "text-slate-600",
  };
  const paymentMeta = PAYMENT_STATUS_LABEL[order.paymentStatus] || {
    text: order.paymentStatus || "",
    className: "text-slate-500",
  };

  const items = order.items || [];
  const maxInitialItems = 2;
  const hasMoreItems = items.length > maxInitialItems;
  const visibleItems = expanded ? items : items.slice(0, maxInitialItems);
  const hiddenCount = items.length - maxInitialItems;

  const isShippedWithTracking =
    order.statusGroup === "SHIPPED" && Boolean(order.trackingCode);

  const handleCopy = (e, value, key) => {
    e.stopPropagation();
    if (!value) return;
    navigator.clipboard?.writeText(value).catch(() => {});
    setCopiedKey(key);
    setTimeout(() => setCopiedKey(null), 1600);
  };

  return (
    <article className="bg-white border-y border-slate-200/80 md:rounded-2xl md:border md:border-slate-200 md:shadow-xs overflow-hidden">
      {/* TẦNG 1: ĐẦU THẺ 1 DÒNG (Mã SO- có nút Copy + Khách & SĐT | Chữ trạng thái màu) */}
      <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-3.5 py-3 md:px-5">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1 min-w-0">
          {/* Mã đơn cửa hàng + nút Copy nhanh */}
          <div className="inline-flex items-center gap-1 shrink-0">
            <span className="font-mono text-xs sm:text-sm font-semibold text-blue-600">
              {order.shopOrderCode}
            </span>
            <button
              type="button"
              onClick={(e) => handleCopy(e, order.shopOrderCode, "code")}
              className="rounded p-0.5 text-slate-400 transition-colors hover:bg-blue-50 hover:text-blue-600"
              title="Sao chép mã đơn cửa hàng"
              aria-label="Sao chép mã đơn cửa hàng"
            >
              {copiedKey === "code" ? (
                <Check className="h-3.5 w-3.5 text-emerald-600" />
              ) : (
                <Copy className="h-3.5 w-3.5" />
              )}
            </button>
          </div>

          <span className="hidden sm:inline text-slate-300">·</span>

          {/* Tên khách & SĐT */}
          <div className="inline-flex items-center gap-1.5 min-w-0 text-xs sm:text-sm text-slate-700">
            <User className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            <span className="truncate font-medium text-slate-800">
              {order.customerName}
            </span>
            {order.customerPhone && (
              <span className="shrink-0 text-xs text-slate-500 tabular-nums">
                · {order.customerPhone}
              </span>
            )}
          </div>
        </div>

        <span
          className={`shrink-0 text-xs sm:text-sm font-semibold ${statusMeta.textClass}`}
        >
          {order.statusLabel || statusMeta.label}
        </span>
      </div>

      {/* TẦNG 2: THÂN THẺ — DANH SÁCH SẢN PHẨM + DÒNG ĐỊA CHỈ GỌN */}
      <div
        onClick={() => onViewDetail?.(order)}
        className="cursor-pointer px-3.5 md:px-5"
      >
        {items.length > 0 ? (
          <div className="divide-y divide-slate-100">
            {visibleItems.map((item) => (
              <div key={item.id} className="flex items-start gap-3 py-3">
                <img
                  src={item.image}
                  alt={item.name}
                  className="h-16 w-16 sm:h-[72px] sm:w-[72px] shrink-0 rounded-lg border border-slate-100 bg-slate-50 object-cover"
                />
                <div className="min-w-0 flex-1">
                  <h3 className="line-clamp-1 text-sm font-medium text-slate-900">
                    {item.name}
                  </h3>
                  <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-500">
                    <span className="truncate">
                      {item.variant ? `Phân loại: ${item.variant}` : "Mặc định"}
                    </span>
                    <span className="shrink-0 font-medium text-slate-600 tabular-nums">
                      x{item.quantity}
                    </span>
                  </div>
                  <div className="mt-2 flex items-center justify-end gap-2">
                    {item.quantity > 1 && item.unitPrice && (
                      <span className="text-[11px] text-slate-400 tabular-nums">
                        {formatVND(item.unitPrice)} / sp
                      </span>
                    )}
                    <span className="text-sm font-semibold text-slate-900 tabular-nums">
                      {formatVND(
                        item.lineTotal ?? item.unitPrice * item.quantity
                      )}
                    </span>
                  </div>
                </div>
              </div>
            ))}
          </div>
        ) : (
          /* Fallback sạch sẽ nếu API danh sách Seller chưa trả về mảng items */
          <div className="flex items-center justify-between gap-3 py-3 text-sm text-slate-700">
            <div className="flex items-center gap-2 min-w-0">
              <Package className="h-4 w-4 shrink-0 text-slate-400" />
              <span className="font-medium text-slate-800">
                {order.totalQuantity} sản phẩm trong đơn
              </span>
              {order.parentOrderCode && (
                <span className="hidden sm:inline text-xs text-slate-400 font-mono">
                  ({order.parentOrderCode})
                </span>
              )}
            </div>
            <span className="text-xs text-blue-600 font-medium shrink-0">
              Xem danh sách SP
            </span>
          </div>
        )}

        {/* Dòng địa chỉ giao hàng gọn 1 dòng */}
        {order.shippingAddress && (
          <div className="flex items-center gap-1.5 border-t border-slate-100 py-2 text-xs text-slate-500">
            <MapPin className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            <span className="truncate">{order.shippingAddress}</span>
          </div>
        )}
      </div>

      {/* Nút Xem thêm N sản phẩm / Thu gọn */}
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

      {/* DẢI VẬN ĐƠN MỎNG (chỉ hiện khi Đang giao có mã vận đơn) */}
      {isShippedWithTracking && (
        <div className="flex flex-wrap items-center gap-2 border-t border-slate-100 bg-slate-50/80 px-3.5 py-2 text-xs text-slate-600 md:px-5">
          <Truck className="h-3.5 w-3.5 shrink-0 text-blue-600" />
          <span className="font-medium text-slate-700">
            {order.carrierName || "Đơn vị vận chuyển"}
          </span>
          <span className="text-slate-300">·</span>
          <span className="font-mono text-slate-700">{order.trackingCode}</span>
          <button
            type="button"
            onClick={(e) => handleCopy(e, order.trackingCode, "tracking")}
            className="inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[11px] font-medium text-blue-600 hover:bg-blue-50"
            title="Sao chép mã vận đơn"
          >
            {copiedKey === "tracking" ? (
              <>
                <Check className="h-3 w-3 text-emerald-600" />
                <span className="text-emerald-600">Đã chép</span>
              </>
            ) : (
              <Copy className="h-3 w-3" />
            )}
          </button>
        </div>
      )}

      {/* TẦNG 3: CHÂN THẺ 2 DÒNG (Đối soát thanh toán bên trái | Tổng thu & Nút bên phải) */}
      <div className="border-t border-slate-100 bg-white px-3.5 py-3 md:px-5">
        {/* Dòng 1 */}
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <div className="flex flex-wrap items-center gap-1.5 text-xs text-slate-500">
            <span className="font-medium text-slate-700">
              {order.paymentMethod}
            </span>
            {paymentMeta.text && (
              <>
                <span className="text-slate-300">·</span>
                <span className={`font-medium ${paymentMeta.className}`}>
                  {paymentMeta.text}
                </span>
              </>
            )}
            {order.createdAtShort && (
              <>
                <span className="text-slate-300">·</span>
                <span className="text-slate-400">{order.createdAtShort}</span>
              </>
            )}
          </div>

          <div className="ml-auto flex items-baseline gap-1.5 text-right">
            <span className="text-xs sm:text-sm text-slate-600">
              Tổng thu ({order.totalQuantity} sản phẩm):
            </span>
            <span className="text-base font-bold text-blue-600 tabular-nums">
              {formatVND(order.totalAmount)}
            </span>
          </div>
        </div>

        {/* Dòng 2: Nút thao tác căn phải (chỉ hiện nút đã có API/handler thật) */}
        <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
          {order.canCancel && onCancelOrder && (
            <button
              type="button"
              onClick={() => onCancelOrder(order)}
              className="h-9 rounded-lg border border-rose-200 bg-white px-3.5 text-xs sm:text-sm font-medium text-rose-600 transition-colors hover:bg-rose-50"
            >
              Từ chối đơn
            </button>
          )}

          {order.canConfirm && onConfirmOrder && (
            <button
              type="button"
              onClick={() => onConfirmOrder(order)}
              className="h-9 rounded-lg bg-blue-600 px-4 text-xs sm:text-sm font-semibold text-white transition-colors hover:bg-blue-700"
            >
              Xác nhận đơn
            </button>
          )}

          {order.canHandover && onHandoverOrder && (
            <button
              type="button"
              onClick={() => onHandoverOrder(order)}
              className="h-9 rounded-lg bg-blue-600 px-4 text-xs sm:text-sm font-semibold text-white transition-colors hover:bg-blue-700"
            >
              Bàn giao ĐVVC
            </button>
          )}

          <button
            type="button"
            onClick={() => onViewDetail?.(order)}
            className="h-9 rounded-lg border border-slate-300 bg-white px-3.5 text-xs sm:text-sm font-medium text-slate-700 transition-colors hover:bg-slate-50"
          >
            Xem chi tiết
          </button>
        </div>
      </div>
    </article>
  );
}

/* ============================================================================
 * COMPONENT CHÍNH: TRANG QUẢN LÝ ĐƠN HÀNG CỬA HÀNG (MẪU 1)
 * ========================================================================== */
export default function SmartShopSellerOrdersSample1({
  orders = MOCK_SELLER_ORDERS,
  activeStatusGroup = "ALL",
  tabCounts = null, // { ALL: 18, PENDING: 2, ... } từ API thật
  searchQuery: controlledSearch,
  onStatusGroupChange,
  onSearchChange,
  onViewDetail = () => {},
  onConfirmOrder,
  onHandoverOrder,
  onCancelOrder,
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

  const computedCounts = useMemo(() => {
    if (tabCounts) return tabCounts;
    const map = { ALL: orders.length };
    for (const tab of SELLER_ORDER_TABS) {
      if (tab.key !== "ALL") {
        map[tab.key] = orders.filter((o) => o.statusGroup === tab.key).length;
      }
    }
    return map;
  }, [orders, tabCounts]);

  // Lọc theo tab và từ khóa (tên khách, SĐT, mã SO-/ORD-, mã vận đơn, tên sản phẩm)
  const filteredOrders = useMemo(() => {
    const q = searchValue.trim().toLowerCase();
    return orders.filter((order) => {
      const matchTab =
        currentTab === "ALL" || order.statusGroup === currentTab;
      if (!matchTab) return false;
      if (!q) return true;
      const matchCode = order.shopOrderCode?.toLowerCase().includes(q);
      const matchParent = order.parentOrderCode?.toLowerCase().includes(q);
      const matchCustomer = order.customerName?.toLowerCase().includes(q);
      const matchPhone = order.customerPhone?.toLowerCase().includes(q);
      const matchTracking = order.trackingCode?.toLowerCase().includes(q);
      const matchAddress = order.shippingAddress?.toLowerCase().includes(q);
      const matchProduct = order.items?.some((it) =>
        it.name?.toLowerCase().includes(q)
      );
      return (
        matchCode ||
        matchParent ||
        matchCustomer ||
        matchPhone ||
        matchTracking ||
        matchAddress ||
        matchProduct
      );
    });
  }, [orders, currentTab, searchValue]);

  return (
    <div className="min-h-[calc(100dvh-56px)] bg-slate-100 md:bg-slate-50 pb-10">
      {/* ĐẦU TRANG GỌN 1 DÒNG + THANH TAB DÍNH SÁT MÉP TRÊN */}
      <div className="sticky top-14 z-20 border-b border-slate-200 bg-white">
        <div className="mx-auto max-w-[880px]">
          <div className="flex items-center justify-between px-3.5 pt-3 pb-1 md:px-4 md:pt-4">
            <div className="flex items-center gap-2">
              <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-blue-50 text-blue-600">
                <ClipboardList className="h-4 w-4" />
              </div>
              <h1 className="text-base sm:text-lg font-bold text-slate-900">
                Quản lý đơn hàng cửa hàng
              </h1>
            </div>
          </div>

          {/* 7 Tab trạng thái cuộn ngang mượt trên Mobile */}
          <nav
            aria-label="Lọc trạng thái đơn hàng cửa hàng"
            className="flex items-center overflow-x-auto px-2 md:px-4 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
          >
            {SELLER_ORDER_TABS.map((tab) => {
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
        {/* Ô tìm kiếm theo tên khách, SĐT, mã đơn, sản phẩm */}
        <div className="bg-white border-b border-slate-200/80 px-3.5 py-2.5 md:mb-4 md:border-0 md:bg-transparent md:p-0">
          <div className="relative">
            <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchValue}
              onChange={(e) => handleSearchInput(e.target.value)}
              placeholder="Tìm theo tên khách, SĐT, mã đơn SO-/ORD- hoặc tên sản phẩm..."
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

        {/* Danh sách đơn cửa hàng */}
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
                : "Chưa có đơn hàng nào của cửa hàng ở trạng thái này."}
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
              <SellerOrderCard
                key={order.id}
                order={order}
                onViewDetail={onViewDetail}
                onConfirmOrder={onConfirmOrder}
                onHandoverOrder={onHandoverOrder}
                onCancelOrder={onCancelOrder}
              />
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
