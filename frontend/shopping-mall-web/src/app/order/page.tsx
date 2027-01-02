'use client';

import Image from "next/image";
import Link from "next/link";
import { useEffect, useState } from "react";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import { MESSAGES, logServerMessage } from "@/lib/messages";
import { getProductEditorialImage } from "../components/magazine/content";
import ActionLink from "../components/ui/ActionLink";
import EmptyState from "../components/ui/EmptyState";
import Skeleton from "../components/ui/Skeleton";
import StatusBanner from "../components/ui/StatusBanner";
import AddressSection from "./AddressSection";
import { useAddressBook } from "./useAddressBook";

const productApiUrl = `${CLIENT_API_URL}/products`;
const orderApiUrl = `${CLIENT_API_URL}/orders`;

const CHECKOUT_ITEMS_KEY = "checkoutItems";
const NO_SELECTION = "no-selection";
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
                    if (!cancelled) setLoadError(NO_SELECTION);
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
                if (!cancelled) setLoadError("주문 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.");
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
                body: JSON.stringify({
                    orderItemCreateDTOList,
                    addressId,
                    deliveryRequest: addressBook.deliveryRequest,
                }),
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
        <main className="mx-auto w-full max-w-3xl px-5 pb-16 pt-3 sm:px-8 sm:pt-8">
            <header className="relative flex min-h-11 items-center justify-between">
                <Link
                    href="/cart"
                    className="-ml-2.5 inline-flex h-11 min-w-11 items-center px-2.5 text-sm text-ink underline-offset-4 hover:underline"
                >
                    뒤로
                </Link>
                <h1 className="pointer-events-none absolute inset-x-12 text-center font-display text-2xl font-normal leading-[1.15] text-ink">
                    주문서
                </h1>
                <div className="w-11" aria-hidden="true" />
            </header>

            {loading ? (
                <Skeleton className="mt-6 space-y-6">
                    <div className="h-24 bg-surface" />
                    <div className="h-44 bg-surface" />
                    <div className="h-32 bg-surface" />
                </Skeleton>
            ) : loadError ? (
                <div className="mt-6">
                    {loadError === NO_SELECTION ? (
                        <EmptyState
                            title="결제할 상품이 없습니다."
                            description="장바구니에서 결제할 상품을 먼저 선택해 주세요."
                            actionHref="/cart"
                            actionLabel="장바구니로 이동"
                        />
                    ) : (
                        <StatusBanner
                            tone="error"
                            action={
                                <ActionLink href="/cart" variant="secondary">
                                    장바구니로 이동
                                </ActionLink>
                            }
                        >
                            {loadError}
                        </StatusBanner>
                    )}
                </div>
            ) : (
                <div className="mt-4">
                    <section aria-label="주문 상품">
                        <ul className="divide-y divide-line">
                            {receiptLines.map((line) => {
                                const imageSrc = getProductEditorialImage(line.id);
                                return (
                                    <li key={line.id} className="flex items-center gap-3.5 py-2.5">
                                        <div className="relative h-[72px] w-[60px] shrink-0 overflow-hidden bg-surface">
                                            <Image
                                                src={imageSrc}
                                                alt={line.name}
                                                fill
                                                unoptimized={imageSrc.endsWith(".svg")}
                                                sizes="60px"
                                                className="object-cover object-top"
                                            />
                                        </div>
                                        <div className="min-w-0 flex-1">
                                            <p className="font-display text-xl font-normal leading-[26px] text-ink">
                                                {line.name}
                                            </p>
                                            <p className="mt-0.5 text-[13px] leading-5 tabular-nums text-ink-secondary">
                                                {line.quantity}개
                                            </p>
                                        </div>
                                        <p className="shrink-0 text-[15px] font-medium leading-[22px] tabular-nums text-ink">
                                            {line.lineTotal.toLocaleString("ko-KR")}원
                                        </p>
                                    </li>
                                );
                            })}
                        </ul>
                    </section>

                    <div className="mt-8">
                        <AddressSection book={addressBook} />
                    </div>

                    {actionError && (
                        <div className="mt-6">
                            <StatusBanner tone="error">{actionError}</StatusBanner>
                        </div>
                    )}

                    <section aria-label="결제 금액" className="mt-10 border-t border-dashed border-ink pt-5">
                        <div className="flex items-center justify-between gap-4">
                            <p className="shrink-0 text-[13px] leading-5 text-ink">
                                결제 금액
                                <span className="block text-ink-secondary">배송비 무료</span>
                            </p>
                            <p className="font-display text-4xl font-normal leading-[1.2] tabular-nums text-ink sm:text-[44px]">
                                {totalPrice.toLocaleString("ko-KR")}원
                            </p>
                        </div>

                        <p className="mt-4 text-xs leading-[18px] text-ink-secondary">
                            토스페이먼츠 · 신용·체크카드
                        </p>

                        <button
                            type="button"
                            onClick={handlePayWithToss}
                            disabled={processing || !sdkReady || Boolean(addressBook.blockedReason)}
                            className="mt-3 flex h-14 w-full cursor-pointer items-center justify-center bg-ink text-base font-medium text-on-ink transition-opacity hover:opacity-90 disabled:cursor-not-allowed disabled:bg-surface disabled:text-ink-muted"
                        >
                            {processing
                                ? "결제 화면을 여는 중..."
                                : addressBook.blockedReason
                                  ? addressBook.blockedReason
                                  : !sdkReady
                                    ? "결제 화면을 준비하는 중..."
                                    : `${totalPrice.toLocaleString("ko-KR")}원 결제하기`}
                        </button>
                    </section>
                </div>
            )}
        </main>
    );
}
