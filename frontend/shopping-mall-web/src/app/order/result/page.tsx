'use client';

import { Suspense, useState } from "react";
import { MESSAGES, logServerMessage } from "@/lib/messages";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import { formatKstDateTime } from "@/lib/date";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import PageShell from "../../components/ui/PageShell";
import Receipt from "../../components/ui/Receipt";
import StatusBanner from "../../components/ui/StatusBanner";

const tossAuthUrl = `${CLIENT_API_URL}/orders/toss/payment/auth`;

type OrderItem = {
    productId: number;
    productName: string | null;
    curOrderItemPrice: number;
    quantity: number;
    totalOrderItemPrice: number;
};

type ConfirmedOrder = {
    orderId: number;
    orderUid: number;
    createdAt?: string | null;
    orderItemResponseDTOList: OrderItem[];
    totalOrderPrice: number;
    orderStatus: string;
};

function OrderResultContent() {
    const searchParams = useSearchParams();
    const paymentKey = searchParams.get("paymentKey");
    const orderId = searchParams.get("orderId");
    const amount = searchParams.get("amount");
    const errorMessage = searchParams.get("message");

    const [status, setStatus] = useState<"idle" | "confirming" | "success" | "failed">("idle");
    const [detail, setDetail] = useState<string>("");
    const [confirmedOrder, setConfirmedOrder] = useState<ConfirmedOrder | null>(null);

    const handleConfirm = async () => {
        if (!paymentKey || !orderId || !amount) {
            setStatus("failed");
            setDetail("결제 정보를 확인하지 못했습니다. 장바구니에서 다시 결제해 주세요.");
            return;
        }

        setStatus("confirming");
        setDetail("");
        try {
            const response = await authFetch(tossAuthUrl, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    paymentKey,
                    orderId: Number(orderId),
                    amount: Number(amount),
                }),
            });

            if (!response.ok) {
                const body = await response.json().catch(() => null);
                setStatus("failed");
                logServerMessage("payment-confirm", body);
                setDetail("결제를 마치지 못했습니다. 장바구니에서 다시 결제해 주세요.");
                return;
            }

            const body = await response.json().catch(() => null);
            setConfirmedOrder(body?.data ?? null);
            setStatus("success");
        } catch {
            setStatus("failed");
            setDetail(MESSAGES.network);
        }
    };

    if (!paymentKey) {
        return (
            <PageShell eyebrow="결제" title="결제 실패" size="sm">
                <EmptyState
                    title="결제가 완료되지 않았습니다."
                    description={errorMessage ?? "결제가 취소되었거나 완료되지 않았습니다. 장바구니에서 다시 결제해 주세요."}
                    actionHref="/cart"
                    actionLabel="장바구니로 돌아가기"
                />
            </PageShell>
        );
    }

    return (
        <PageShell eyebrow="결제" title={status === "success" ? "결제 완료" : "결제 승인"} size="sm">
            {status === "success" ? (
                <div className="space-y-6">
                    <StatusBanner tone="success">결제가 정상적으로 승인되었습니다.</StatusBanner>

                    {confirmedOrder ? (
                        <Receipt
                            heading="영수증"
                            badge="결제 완료"
                            meta={[{ label: "주문 번호", value: String(confirmedOrder.orderUid) }]}
                            items={confirmedOrder.orderItemResponseDTOList.map((item) => ({
                                id: item.productId,
                                name: item.productName ?? "상품 정보 없음",
                                unitPrice: item.curOrderItemPrice,
                                quantity: item.quantity,
                                lineTotal: item.totalOrderItemPrice,
                            }))}
                            orderDate={formatKstDateTime(confirmedOrder.createdAt)}
                            totalLabel="결제 금액"
                            totalPrice={confirmedOrder.totalOrderPrice}
                        />
                    ) : (
                        <div className="border border-line-strong bg-background p-6 text-xs text-ink-secondary">
                            <p>주문 번호 {orderId}</p>
                            {amount && <p className="mt-1">결제 금액 {Number(amount).toLocaleString("ko-KR")}원</p>}
                        </div>
                    )}

                    <div className="grid grid-cols-2 gap-3">
                        <Link
                            href="/orders"
                            className="inline-flex h-11 items-center justify-center border border-ink bg-ink text-xs font-medium text-on-ink transition-colors hover:bg-ink/85"
                        >
                            주문 내역 보기
                        </Link>
                        <Link
                            href="/"
                            className="inline-flex h-11 items-center justify-center border border-line-strong bg-background text-xs font-medium text-ink transition-colors hover:bg-surface"
                        >
                            매거진으로
                        </Link>
                    </div>
                </div>
            ) : (
                <div className="space-y-6">
                    <div className="border border-line bg-surface p-5 text-sm text-ink-secondary">
                        <p>결제 인증이 완료되었습니다. 아래 버튼을 눌러 최종 승인을 확정해 주세요.</p>
                        <dl className="mt-4 space-y-1.5 border-t border-line pt-4 text-xs">
                            <div className="flex justify-between">
                                <dt className="text-ink-muted">주문 번호</dt>
                                <dd className="tabular-nums text-ink">{orderId}</dd>
                            </div>
                            {amount && (
                                <div className="flex justify-between">
                                    <dt className="text-ink-muted">금액</dt>
                                    <dd className="tabular-nums text-ink">{Number(amount).toLocaleString("ko-KR")}원</dd>
                                </div>
                            )}
                        </dl>
                    </div>

                    <Button
                        variant="primary"
                        size="lg"
                        fullWidth
                        onClick={handleConfirm}
                        disabled={status === "confirming"}
                    >
                        {status === "confirming" ? "승인 중..." : "결제 승인 확정"}
                    </Button>

                    {status === "failed" && <StatusBanner tone="error">{detail}</StatusBanner>}
                </div>
            )}
        </PageShell>
    );
}

export default function OrderResultPage() {
    return (
        <Suspense
            fallback={
                <PageShell eyebrow="결제" title="결제 확인" size="sm">
                    <div className="h-40 animate-pulse border border-line bg-surface" />
                </PageShell>
            }
        >
            <OrderResultContent />
        </Suspense>
    );
}
