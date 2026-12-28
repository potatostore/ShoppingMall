import Link from "next/link";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { SERVER_API_URL, reissuePagePath } from "@/lib/api";
import type { ShippingInfo } from "@/lib/address";
import EmptyState from "../components/ui/EmptyState";
import PageShell from "../components/ui/PageShell";
import Receipt from "../components/ui/Receipt";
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

type Product = {
    productId: number;
    name: string;
    price: number;
};

// createdAt 은 시간대 없는 서버 시각이라 Date 로 바꾸지 않고 날짜 글자만 쓴다.
// 서버 시간대 설정에 따라 9시간 어긋날 수 있어 시각은 보여 주지 않는다
function formatOrderDate(createdAt?: string | null) {
    return createdAt ? `${createdAt.slice(0, 10).replaceAll("-", ". ")}.` : undefined;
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
            <PageShell eyebrow="주문" title="주문 내역" size="md">
                <EmptyState
                    title={status === 401 ? "로그인이 필요합니다." : "주문 내역을 불러오지 못했습니다."}
                    description={
                        status === 401
                            ? "주문 내역을 확인하려면 로그인해 주세요."
                            : "잠시 후 다시 시도해 주세요."
                    }
                    actionHref={status === 401 ? "/login" : "/"}
                    actionLabel={status === 401 ? "로그인하러 가기" : "매거진으로"}
                />
            </PageShell>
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
        <PageShell
            eyebrow="주문"
            title="주문 내역"
            size="md"
            actions={
                <Link href="/profile" className="inline-flex min-h-11 items-center text-sm text-ink-secondary underline underline-offset-4 hover:text-ink">
                    내 정보
                </Link>
            }
        >
            {orders.length === 0 ? (
                <EmptyState
                    title="아직 주문 내역이 없습니다."
                    description="마음에 드는 상품을 장바구니에 담고 첫 주문을 진행해 보세요."
                    actionHref="/products"
                    actionLabel="전체 상품 보기"
                />
            ) : (
                <div className="space-y-6">
                    {orders.map((order) => (
                        <Receipt
                            key={order.orderId}
                            heading="주문 영수증"
                            badge={STATUS_LABEL[order.orderStatus] ?? "확인 중"}
                            meta={[{ label: "주문 번호", value: String(order.orderUid) }]}
                            items={order.orderItemResponseDTOList.map((item) => {
                                const fallback = productMap.get(item.productId);
                                return {
                                    id: item.productId,
                                    name: item.productName ?? fallback?.name ?? "상품 정보 없음",
                                    unitPrice: item.curOrderItemPrice,
                                    quantity: item.quantity,
                                    lineTotal: item.totalOrderItemPrice,
                                };
                            })}
                            orderDate={formatOrderDate(order.createdAt)}
                            totalLabel="총 결제 금액"
                            totalPrice={order.totalOrderPrice}
                            details={
                                order.shippingInfo ? (
                                    <dl className="space-y-1 break-keep text-xs wrap-anywhere">
                                        <div className="flex gap-3">
                                            <dt className="w-14 shrink-0 text-ink-muted">받는 사람</dt>
                                            <dd className="min-w-0 text-ink">{order.shippingInfo.recipientName}</dd>
                                        </div>
                                        <div className="flex gap-3">
                                            <dt className="w-14 shrink-0 text-ink-muted">주소</dt>
                                            <dd className="min-w-0 text-ink">
                                                ({order.shippingInfo.zipCode}) {order.shippingInfo.address1} {order.shippingInfo.address2}
                                            </dd>
                                        </div>
                                    </dl>
                                ) : (
                                    <p className="text-xs text-ink-muted">배송지 정보 없음</p>
                                )
                            }
                            headerAction={
                                (order.orderStatus === "PENDING" || order.orderStatus === "PAID") && (
                                    <CancelOrderButton
                                        orderId={order.orderId}
                                        paid={order.orderStatus === "PAID"}
                                    />
                                )
                            }
                            footer={
                                order.orderStatus === "CANCELING" && (
                                    <p className="break-keep text-sm text-ink-secondary">
                                        {"환불을 확인하고 있습니다. 완료되면 '취소됨'으로 바뀝니다."}
                                    </p>
                                )
                            }
                        />
                    ))}
                </div>
            )}
        </PageShell>
    );
}
