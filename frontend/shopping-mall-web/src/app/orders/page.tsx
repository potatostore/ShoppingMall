import Link from "next/link";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { SERVER_API_URL, reissuePagePath } from "@/lib/api";
import type { ShippingInfo } from "@/lib/address";
import ActionLink from "../components/ui/ActionLink";
import EmptyState from "../components/ui/EmptyState";
import StatusBanner from "../components/ui/StatusBanner";
import CancelOrderButton from "./CancelOrderButton";

const orderApiUrl = `${SERVER_API_URL}/orders`;
const productApiUrl = `${SERVER_API_URL}/products`;

type OrderItem = {
    productId: number;
    productName: string | null;
    curOrderItemPrice: number;
    quantity: number;
    totalOrderItemPrice: number;
};

type OrderStatus = "PENDING" | "PAYING" | "PAID" | "FAILED" | "CANCELING" | "CANCELED" | "EXPIRED";

type Order = {
    orderId: number;
    orderUid: number;
    createdAt?: string | null;
    orderItemResponseDTOList: OrderItem[];
    totalOrderPrice: number;
    orderStatus: OrderStatus;
    shippingInfo?: ShippingInfo | null;
};

const STATUS_LABEL: Record<OrderStatus, string> = {
    PENDING: "결제 대기",
    PAYING: "결제 확인 중",
    PAID: "결제 완료",
    FAILED: "결제 실패",
    CANCELING: "환불 처리 중",
    CANCELED: "취소됨",
    EXPIRED: "시간 만료",
};

function getStatusBadgeClass(status: OrderStatus): string {
    if (status === "PAID") return "border border-ink bg-ink text-on-ink";
    if (status === "CANCELED" || status === "FAILED" || status === "EXPIRED") {
        return "border border-line bg-background text-ink-muted";
    }
    return "border border-ink bg-background text-ink";
}

type Product = {
    productId: number;
    name: string;
    price: number;
};

// createdAt 은 시간대 없는 서버 시각이라 Date 로 바꾸지 않고 날짜 글자만 쓴다.
// 서버 시간대 설정에 따라 9시간 어긋날 수 있어 시각은 보여 주지 않는다
function formatOrderDate(createdAt?: string | null) {
    return createdAt ? createdAt.slice(0, 10).replaceAll("-", ".") : undefined;
}

async function getMyOrders(): Promise<{ status: number; orders: Order[] | null }> {
    const cookieStore = await cookies();

    try {
        const res = await fetch(`${orderApiUrl}/me`, {
            cache: "no-store",
            headers: { Cookie: cookieStore.toString() },
        });

        if (!res.ok) {
            return { status: res.status, orders: null };
        }

        const { data } = await res.json();
        return { status: res.status, orders: data };
    } catch {
        return { status: 500, orders: null };
    }
}

async function getProductsByIds(productIds: number[]): Promise<Product[]> {
    const products = await Promise.all(
        productIds.map(async (productId) => {
            try {
                const res = await fetch(`${productApiUrl}/${productId}`, { cache: "no-store" });
                if (!res.ok) return null;
                const { data } = await res.json();
                return data as Product;
            } catch {
                return null;
            }
        })
    );
    return products.filter((product): product is Product => product !== null);
}

function PageHeader() {
    return (
        <header className="relative flex min-h-11 items-center justify-between">
            <Link
                href="/"
                className="-ml-2.5 inline-flex h-11 min-w-11 items-center px-2.5 text-sm text-ink underline-offset-4 hover:underline"
            >
                뒤로
            </Link>
            <h1 className="pointer-events-none absolute inset-x-12 text-center font-display text-2xl font-normal leading-[1.15] text-ink">
                주문 내역
            </h1>
            <div className="w-11" aria-hidden="true" />
        </header>
    );
}

export default async function OrdersPage({
    searchParams,
}: {
    searchParams: Promise<{ reissued?: string }>;
}) {
    const { reissued } = await searchParams;
    const { status, orders } = await getMyOrders();

    if (status === 401 && !reissued) {
        redirect(reissuePagePath("/orders"));
    }

    if (!orders) {
        return (
            <main className="mx-auto w-full max-w-3xl px-5 pb-16 pt-3 sm:px-8 sm:pt-8">
                <PageHeader />
                <div className="mt-6">
                    {status === 401 ? (
                        <EmptyState
                            title="로그인이 필요합니다."
                            description="주문 내역을 확인하려면 로그인해 주세요."
                            actionHref="/login"
                            actionLabel="로그인하러 가기"
                        />
                    ) : (
                        <StatusBanner
                            tone="error"
                            action={
                                <ActionLink href="/orders" variant="secondary">
                                    다시 시도
                                </ActionLink>
                            }
                        >
                            주문 내역을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.
                        </StatusBanner>
                    )}
                </div>
            </main>
        );
    }

    const missingNameIds = [
        ...new Set(
            orders.flatMap((order) =>
                order.orderItemResponseDTOList
                    .filter((item) => !item.productName)
                    .map((item) => item.productId)
            )
        ),
    ];
    const products = await getProductsByIds(missingNameIds);
    const productMap = new Map(products.map((p) => [p.productId, p]));

    return (
        <main className="mx-auto w-full max-w-3xl px-5 pb-16 pt-3 sm:px-8 sm:pt-8">
            <PageHeader />

            {orders.length === 0 ? (
                <div className="mt-6">
                    <EmptyState
                        title="아직 주문 내역이 없습니다."
                        description="마음에 드는 상품을 장바구니에 담고 첫 주문을 진행해 보세요."
                        actionHref="/products"
                        actionLabel="전체 상품 보기"
                    />
                </div>
            ) : (
                <div className="mt-4">
                    {orders.map((order) => {
                        const orderDate = formatOrderDate(order.createdAt);
                        const items = order.orderItemResponseDTOList.map((item) => {
                            const fallback = productMap.get(item.productId);
                            return {
                                id: item.productId,
                                name: item.productName ?? fallback?.name ?? "상품 정보 없음",
                                quantity: item.quantity,
                            };
                        });
                        const totalQuantity = items.reduce((sum, item) => sum + item.quantity, 0);
                        const isMuted =
                            order.orderStatus === "CANCELED" ||
                            order.orderStatus === "FAILED" ||
                            order.orderStatus === "EXPIRED";
                        const canCancel =
                            order.orderStatus === "PENDING" || order.orderStatus === "PAID";

                        return (
                            <article
                                key={order.orderId}
                                className="border-t border-dashed border-ink pb-4 pt-4"
                            >
                                <div className="flex items-center justify-between gap-3 text-[13px] leading-[22px] text-ink-secondary">
                                    <span className="min-w-0 truncate tabular-nums">
                                        {orderDate
                                            ? `${orderDate} · ${order.orderUid}`
                                            : `주문번호 ${order.orderUid}`}
                                    </span>
                                    <span
                                        className={`shrink-0 px-2 text-[13px] font-bold leading-[22px] whitespace-nowrap ${getStatusBadgeClass(order.orderStatus)}`}
                                    >
                                        {STATUS_LABEL[order.orderStatus] ?? "확인 중"}
                                    </span>
                                </div>

                                {items.length <= 1 ? (
                                    <h2
                                        className={`mt-2 font-sans text-[17px] font-medium leading-[25px] ${
                                            isMuted ? "text-ink-muted" : "text-ink"
                                        }`}
                                    >
                                        {items[0]?.name ?? "상품 정보 없음"}
                                    </h2>
                                ) : (
                                    <ul className="mt-2 space-y-1">
                                        {items.map((item) => (
                                            <li
                                                key={item.id}
                                                className="flex items-baseline justify-between gap-3"
                                            >
                                                <h2
                                                    className={`font-sans text-[17px] font-medium leading-[25px] ${
                                                        isMuted ? "text-ink-muted" : "text-ink"
                                                    }`}
                                                >
                                                    {item.name}
                                                </h2>
                                                <span className="shrink-0 text-[13px] leading-5 tabular-nums text-ink-secondary">
                                                    {item.quantity}개
                                                </span>
                                            </li>
                                        ))}
                                    </ul>
                                )}

                                <p
                                    className={`mt-1.5 text-[15px] font-bold leading-6 tabular-nums ${
                                        isMuted ? "text-ink-muted" : "text-ink"
                                    }`}
                                >
                                    {totalQuantity}개 · {order.totalOrderPrice.toLocaleString("ko-KR")}원
                                </p>

                                {order.shippingInfo ? (
                                    <p className="mt-1 break-keep text-[13px] leading-5 text-ink-secondary wrap-anywhere">
                                        받는 곳:{" "}
                                        {[
                                            order.shippingInfo.recipientName,
                                            order.shippingInfo.address1,
                                            order.shippingInfo.address2,
                                        ]
                                            .filter(Boolean)
                                            .join(", ")}
                                    </p>
                                ) : (
                                    <p className="mt-1 text-[13px] leading-5 text-ink-muted">
                                        배송지 정보 없음
                                    </p>
                                )}

                                {order.orderStatus === "CANCELING" && (
                                    <p className="mt-2 break-keep text-[13px] leading-5 text-ink-secondary">
                                        {"환불을 확인하고 있습니다. 완료되면 '취소됨'으로 바뀝니다."}
                                    </p>
                                )}

                                {canCancel && (
                                    <div className="mt-0.5 flex justify-end">
                                        <CancelOrderButton
                                            orderId={order.orderId}
                                            paid={order.orderStatus === "PAID"}
                                        />
                                    </div>
                                )}
                            </article>
                        );
                    })}
                </div>
            )}
        </main>
    );
}
