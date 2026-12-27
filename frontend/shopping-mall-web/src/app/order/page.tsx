'use client';

import Link from "next/link";
import { useEffect, useState } from "react";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import { MESSAGES, logServerMessage } from "@/lib/messages";
import Button from "../components/ui/Button";
import EmptyState from "../components/ui/EmptyState";
import PageShell from "../components/ui/PageShell";
import Receipt from "../components/ui/Receipt";
import StatusBanner from "../components/ui/StatusBanner";
import AddressSection from "./AddressSection";
import { useAddressBook } from "./useAddressBook";

const productApiUrl = `${CLIENT_API_URL}/products`;
const orderApiUrl = `${CLIENT_API_URL}/orders`;

const CHECKOUT_ITEMS_KEY = "checkoutItems";
const TOSS_CLIENT_KEY =
    process.env.NEXT_PUBLIC_TOSS_CLIENT_KEY ?? "test_ck_DpexMgkW36xxbXXGBwoMrGbR5ozO";

declare global {
    interface Window {
        TossPayments?: (clientKey: string) => {
            requestPayment: (method: string, params: Record<string, unknown>) => Promise<void>;
        };
    }
}

type CheckoutItem = {
    productId: number;
    quantity: number;
};

type Product = {
    productId: number;
    name: string;
    price: number;
};

export default function OrderPage() {
    const [checkoutItems, setCheckoutItems] = useState<CheckoutItem[]>([]);
    const [products, setProducts] = useState<Product[]>([]);
    const [loading, setLoading] = useState<boolean>(true);
    const [loadError, setLoadError] = useState<string | null>(null);
    const [actionError, setActionError] = useState<string | null>(null);
    const [sdkReady, setSdkReady] = useState<boolean>(
        () => typeof window !== "undefined" && Boolean(window.TossPayments)
    );
    const [processing, setProcessing] = useState<boolean>(false);
    const addressBook = useAddressBook();

    useEffect(() => {
        let cancelled = false;
        const loadOrderSummary = async () => {
            try {
                const raw = sessionStorage.getItem(CHECKOUT_ITEMS_KEY);
                const parsed: CheckoutItem[] = raw ? JSON.parse(raw) : [];

                if (parsed.length === 0) {
                    if (!cancelled) setLoadError("장바구니에서 결제할 상품을 먼저 선택해 주세요.");
                    return;
                }

                const productList = await Promise.all(
                    parsed.map(async (item) => {
                        const res = await fetch(`${productApiUrl}/${item.productId}`);
                        if (!res.ok) return null;
                        const { data } = await res.json();
                        return data as Product;
                    })
                );

                if (!cancelled) {
                    setCheckoutItems(parsed);
                    setProducts(productList.filter((product): product is Product => product !== null));
                }
            } catch {
                if (!cancelled) setLoadError("주문 정보를 불러오지 못했습니다.");
            } finally {
                if (!cancelled) setLoading(false);
            }
        };

        loadOrderSummary();
        return () => {
            cancelled = true;
        };
    }, []);

    useEffect(() => {
        if (sdkReady) return;
        if (window.TossPayments) {
            const timer = setTimeout(() => setSdkReady(true), 0);
            return () => clearTimeout(timer);
        }

        const script = document.createElement("script");
        script.src = "https://js.tosspayments.com/v1/payment";
        script.onload = () => setSdkReady(true);
        document.head.appendChild(script);
    }, [sdkReady]);

    const productMap = new Map(products.map((p) => [p.productId, p]));

    const receiptLines = checkoutItems.map((item) => {
        const product = productMap.get(item.productId);
        const unitPrice = product?.price ?? 0;
        return {
            id: item.productId,
            name: product?.name ?? "상품 정보 없음",
            unitPrice,
            quantity: item.quantity,
            lineTotal: unitPrice * item.quantity,
        };
    });

    const totalPrice = receiptLines.reduce((sum, line) => sum + line.lineTotal, 0);

    const handlePayWithToss = async () => {
        setActionError(null);
        if (checkoutItems.length === 0) {
            setActionError("결제할 상품이 없습니다. 장바구니에서 결제할 상품을 선택해 주세요.");
            return;
        }
        if (!sdkReady || !window.TossPayments) {
            setActionError("결제 화면을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.");
            return;
        }

        const addressId = addressBook.selected?.addressId;
        if (!addressId || addressBook.blockedReason) {
            setActionError("배송지를 선택해 주세요.");
            return;
        }

        setProcessing(true);
        try {
            const orderItemCreateDTOList = checkoutItems.map((item) => ({
                productId: item.productId,
                quantity: item.quantity,
            }));

            const response = await authFetch(orderApiUrl, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ orderItemCreateDTOList, addressId, deliveryRequest: addressBook.deliveryRequest }),
            });

            if (response.status === 401) {
                setActionError("로그인이 필요합니다. 로그인 후 다시 시도해 주세요.");
                return;
            }

            // 404 는 상품·배송지 모두 가능해서, 목록을 다시 받아 고른 배송지가 사라졌는지로 가른다
            if (response.status === 404) {
                const latest = await addressBook.reload("none");
                if (latest && !latest.some((address) => address.addressId === addressId)) {
                    addressBook.setNotice(MESSAGES.addressNotFound);
                    addressBook.setView({ type: "list" });
                    document.getElementById("address-section")?.scrollIntoView({ block: "start" });
                    return;
                }
            }

            if (!response.ok) {
                const body = await response.json().catch(() => null);
                logServerMessage("order", body);
                setActionError("주문을 접수하지 못했습니다. 잠시 후 다시 시도해 주세요.");
                return;
            }

            const { data: order } = await response.json();

            const firstProduct = productMap.get(checkoutItems[0].productId);
            const orderName =
                checkoutItems.length > 1
                    ? `${firstProduct?.name ?? "상품"} 외 ${checkoutItems.length - 1}건`
                    : (firstProduct?.name ?? "주문 상품");

            const tossPayments = window.TossPayments(TOSS_CLIENT_KEY);
            await tossPayments.requestPayment("카드", {
                amount: order.totalOrderPrice,
                orderId: String(order.orderUid),
                orderName,
                successUrl: `${window.location.origin}/order/result`,
                failUrl: `${window.location.origin}/order/result`,
                customerName: "구매자",
            });
        } catch {
            setActionError("결제 화면을 열지 못했습니다. 잠시 후 다시 시도해 주세요.");
        } finally {
            setProcessing(false);
        }
    };

    return (
        <PageShell
            eyebrow="주문"
            title="주문 · 결제"
            actions={
                <Link href="/cart" className="inline-flex min-h-11 items-center text-sm text-ink-secondary underline underline-offset-4 hover:text-ink">
                    장바구니로 돌아가기
                </Link>
            }
        >
            {loading ? (
                <div className="grid gap-10 lg:grid-cols-[1fr_380px]">
                    <div className="h-64 animate-pulse border border-line bg-surface" />
                    <div className="h-80 animate-pulse border border-line bg-surface" />
                </div>
            ) : loadError ? (
                <EmptyState
                    title={loadError}
                    actionHref="/cart"
                    actionLabel="장바구니로 이동"
                />
            ) : (
                <div className="grid gap-10 lg:grid-cols-[1fr_380px]">
                    <div className="min-w-0 space-y-8">
                        <AddressSection book={addressBook} />

                        <section>
                            <h2 className="mb-4 text-xs text-ink-muted">
                                ORDER ITEMS ({receiptLines.length})
                            </h2>
                            <ul className="divide-y divide-line border-y border-line">
                                {receiptLines.map((line) => (
                                    <li key={line.id} className="flex items-center justify-between gap-4 py-4">
                                        <div className="flex min-w-0 items-center gap-4">
                                            <div className="flex h-14 w-12 shrink-0 items-center justify-center border border-line bg-surface text-base text-ink-muted">
                                                {line.name.slice(0, 1)}
                                            </div>
                                            <div className="min-w-0">
                                                <p className="truncate text-sm font-medium text-ink">{line.name}</p>
                                                <p className="mt-0.5 text-xs tabular-nums text-ink-secondary">
                                                    {line.unitPrice.toLocaleString("ko-KR")}원 × {line.quantity}개
                                                </p>
                                            </div>
                                        </div>
                                        <p className="shrink-0 text-sm font-semibold tabular-nums text-ink">
                                            {line.lineTotal.toLocaleString("ko-KR")}원
                                        </p>
                                    </li>
                                ))}
                            </ul>
                        </section>

                        <section>
                            <h2 className="mb-4 text-xs text-ink-muted">
                                결제 수단
                            </h2>
                            <div className="grid gap-3 sm:grid-cols-3">
                                <button
                                    type="button"
                                    onClick={handlePayWithToss}
                                    disabled={processing || !sdkReady || Boolean(addressBook.blockedReason)}
                                    className="flex h-14 cursor-pointer flex-col items-center justify-center border border-ink bg-ink text-on-ink transition-colors hover:bg-ink/85 disabled:cursor-not-allowed disabled:opacity-45"
                                >
                                    <span className="text-sm font-medium">
                                        {processing ? "처리 중..." : "토스페이먼츠"}
                                    </span>
                                    <span className="text-xs text-on-ink/70">신용·체크카드</span>
                                </button>
                                <button
                                    type="button"
                                    disabled
                                    className="flex h-14 flex-col items-center justify-center border border-line bg-surface text-ink-muted"
                                >
                                    <span className="text-sm font-medium">카카오페이</span>
                                    <span className="text-xs">준비 중</span>
                                </button>
                                <button
                                    type="button"
                                    disabled
                                    className="flex h-14 flex-col items-center justify-center border border-line bg-surface text-ink-muted"
                                >
                                    <span className="text-sm font-medium">네이버페이</span>
                                    <span className="text-xs">준비 중</span>
                                </button>
                            </div>
                        </section>

                        {actionError && <StatusBanner tone="error">{actionError}</StatusBanner>}
                    </div>

                    <aside className="lg:sticky lg:top-24 lg:self-start">
                        <Receipt
                            heading="주문서"
                            badge="결제 예정"
                            meta={[{ label: "상품 수", value: `${receiptLines.length}건` }]}
                            items={receiptLines}
                            totalLabel="결제 예정 금액"
                            totalPrice={totalPrice}
                            footer={
                                <Button
                                    variant="primary"
                                    size="lg"
                                    fullWidth
                                    onClick={handlePayWithToss}
                                    disabled={processing || !sdkReady || Boolean(addressBook.blockedReason)}
                                >
                                    {processing
                                        ? "결제 화면을 여는 중..."
                                        : addressBook.blockedReason
                                          ? addressBook.blockedReason
                                          : !sdkReady
                                          ? "결제 화면을 준비하는 중..."
                                          : `${totalPrice.toLocaleString("ko-KR")}원 결제하기`}
                                </Button>
                            }
                        />
                    </aside>
                </div>
            )}
        </PageShell>
    );
}
