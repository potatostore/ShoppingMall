'use client';

import Link from "next/link";
import { MESSAGES } from "@/lib/messages";
import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import Button from "../components/ui/Button";
import EmptyState from "../components/ui/EmptyState";
import PageShell from "../components/ui/PageShell";
import QuantityStepper from "../components/ui/QuantityStepper";
import StatusBanner from "../components/ui/StatusBanner";

const cartApiUrl = `${CLIENT_API_URL}/carts`;
const CHECKOUT_ITEMS_KEY = "checkoutItems";

type CartItem = {
    cartItemId: number;
    productItemId: number;
    quantity: number;
    productName: string;
    productPrice: number;
};

type Cart = {
    userId: number;
    cartItemList: CartItem[];
    totalCartPrice: number;
};

type CartLineItem = {
    cartItemId: number;
    productItemId: number;
    productName: string;
    productPrice: number;
    quantity: number;
    checked: boolean;
};

export default function CartPage() {
    const router = useRouter();
    const [items, setItems] = useState<CartLineItem[]>([]);
    const [originalQuantities, setOriginalQuantities] = useState<Map<number, number>>(new Map());
    const [loading, setLoading] = useState<boolean>(true);
    const [loadState, setLoadState] = useState<"ok" | "unauthorized" | "error">("ok");
    const [actionError, setActionError] = useState<string | null>(null);
    const [checkingOut, setCheckingOut] = useState<boolean>(false);

    useEffect(() => {
        let cancelled = false;
        const loadCart = async () => {
            try {
                const cartRes = await authFetch(`${cartApiUrl}/me`);
                if (cancelled) return;

                if (cartRes.status === 401) {
                    setLoadState("unauthorized");
                    return;
                }
                if (!cartRes.ok) {
                    setLoadState("error");
                    return;
                }

                const { data: cartData }: { data: Cart } = await cartRes.json();
                if (cancelled) return;

                setItems(
                    cartData.cartItemList.map((item) => ({
                        cartItemId: item.cartItemId,
                        productItemId: item.productItemId,
                        productName: item.productName,
                        productPrice: item.productPrice,
                        quantity: item.quantity,
                        checked: true,
                    }))
                );
                setOriginalQuantities(
                    new Map(cartData.cartItemList.map((item) => [item.cartItemId, item.quantity]))
                );
            } catch {
                if (!cancelled) setLoadState("error");
            } finally {
                if (!cancelled) setLoading(false);
            }
        };

        loadCart();
        return () => {
            cancelled = true;
        };
    }, []);

    const toggleChecked = (cartItemId: number) => {
        setItems((prev) =>
            prev.map((item) =>
                item.cartItemId === cartItemId ? { ...item, checked: !item.checked } : item
            )
        );
    };

    const allChecked = items.length > 0 && items.every((item) => item.checked);

    const toggleAll = () => {
        const next = !allChecked;
        setItems((prev) => prev.map((item) => ({ ...item, checked: next })));
    };

    const changeQuantity = (cartItemId: number, quantity: number) => {
        setItems((prev) =>
            prev.map((item) =>
                item.cartItemId === cartItemId ? { ...item, quantity } : item
            )
        );
    };

    const handleDeleteItem = async (cartItemId: number, productItemId: number) => {
        setActionError(null);
        try {
            const response = await authFetch(`${cartApiUrl}/items/${productItemId}`, {
                method: "DELETE",
            });

            if (!response.ok) {
                setActionError("상품을 삭제하지 못했습니다. 잠시 후 다시 시도해 주세요.");
                return;
            }

            setItems((prev) => prev.filter((item) => item.cartItemId !== cartItemId));
            setOriginalQuantities((prev) => {
                const next = new Map(prev);
                next.delete(cartItemId);
                return next;
            });
        } catch {
            setActionError(MESSAGES.network);
        }
    };

    const selectedItems = items.filter((item) => item.checked);
    const selectedTotal = selectedItems.reduce(
        (sum, item) => sum + item.productPrice * item.quantity,
        0
    );

    // 전환 시점 배치 동기화: 변경된 수량만 한 번의 PATCH로 반영 후 주문 페이지로 이동
    const handleCheckout = async () => {
        setActionError(null);
        if (selectedItems.length === 0) {
            setActionError("결제할 상품을 선택해 주세요.");
            return;
        }

        setCheckingOut(true);
        try {
            const changedItems = items.filter(
                (item) => originalQuantities.get(item.cartItemId) !== item.quantity
            );

            if (changedItems.length > 0) {
                const response = await authFetch(`${cartApiUrl}/me`, {
                    method: "PATCH",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify({
                        cartItemUpdateDTOList: changedItems.map((item) => ({
                            productId: item.productItemId,
                            quantity: item.quantity,
                        })),
                    }),
                });

                if (!response.ok) {
                    setActionError("수량을 저장하지 못했습니다. 잠시 후 다시 시도해 주세요.");
                    return;
                }
            }

            sessionStorage.setItem(
                CHECKOUT_ITEMS_KEY,
                JSON.stringify(
                    selectedItems.map((item) => ({
                        productId: item.productItemId,
                        quantity: item.quantity,
                    }))
                )
            );
            router.push("/order");
        } catch {
            setActionError(MESSAGES.network);
        } finally {
            setCheckingOut(false);
        }
    };

    return (
        <PageShell
            eyebrow="쇼핑"
            title="장바구니"
            actions={
                items.length > 0 && (
                    <span className="text-xs tabular-nums text-ink-muted">
                        {selectedItems.length} / {items.length} SELECTED
                    </span>
                )
            }
        >
            {loading ? (
                <div className="space-y-4">
                    {Array.from({ length: 3 }).map((_, idx) => (
                        <div key={idx} className="h-24 animate-pulse border border-line bg-surface" />
                    ))}
                </div>
            ) : loadState === "unauthorized" ? (
                <EmptyState
                    title="로그인이 필요합니다."
                    description="장바구니에 담은 상품을 확인하려면 로그인해 주세요."
                    actionHref="/login"
                    actionLabel="로그인하러 가기"
                />
            ) : loadState === "error" ? (
                <EmptyState
                    title="장바구니를 불러오지 못했습니다."
                    description="잠시 후 다시 시도해 주세요."
                    actionHref="/products"
                    actionLabel="전체 상품 보기"
                />
            ) : items.length === 0 ? (
                <EmptyState
                    title="장바구니가 비어 있습니다."
                    description="매거진이나 전체 상품에서 마음에 드는 옷을 담아 보세요."
                    actionHref="/products"
                    actionLabel="전체 상품 보기"
                />
            ) : (
                <div className="grid gap-10 lg:grid-cols-[1fr_340px]">
                    <div>
                        <div className="mb-3 flex items-center justify-between border-b border-line pb-3">
                            <label className="inline-flex cursor-pointer items-center gap-2.5 text-xs font-medium text-ink">
                                <input
                                    type="checkbox"
                                    checked={allChecked}
                                    onChange={toggleAll}
                                    className="h-4 w-4 accent-ink"
                                />
                                <span>전체 선택 ({selectedItems.length}/{items.length})</span>
                            </label>
                        </div>

                        <ul className="divide-y divide-line border-b border-line">
                            {items.map((item) => {
                                const lineTotal = item.productPrice * item.quantity;
                                return (
                                    <li key={item.cartItemId} className="flex flex-col gap-4 py-5 sm:flex-row sm:items-center sm:justify-between">
                                        <div className="flex items-start gap-3.5">
                                            <input
                                                type="checkbox"
                                                checked={item.checked}
                                                onChange={() => toggleChecked(item.cartItemId)}
                                                aria-label={`${item.productName} 선택`}
                                                className="mt-1 h-4 w-4 shrink-0 accent-ink"
                                            />
                                            <Link
                                                href={`/products/${item.productItemId}`}
                                                className="flex h-16 w-14 shrink-0 items-center justify-center border border-line bg-surface text-lg text-ink-muted"
                                            >
                                                {item.productName.slice(0, 1)}
                                            </Link>
                                            <div className="min-w-0">
                                                <Link
                                                    href={`/products/${item.productItemId}`}
                                                    className="block truncate text-sm font-medium text-ink hover:underline hover:underline-offset-4"
                                                >
                                                    {item.productName}
                                                </Link>
                                                <p className="mt-1 text-xs tabular-nums text-ink-secondary">
                                                    {item.productPrice.toLocaleString("ko-KR")}원
                                                </p>
                                            </div>
                                        </div>

                                        <div className="flex items-center justify-between gap-4 pl-7 sm:justify-end sm:pl-0">
                                            <QuantityStepper
                                                compact
                                                value={item.quantity}
                                                min={1}
                                                onChange={(next) => changeQuantity(item.cartItemId, next)}
                                            />
                                            <p className="w-24 text-right text-sm font-semibold tabular-nums text-ink">
                                                {lineTotal.toLocaleString("ko-KR")}원
                                            </p>
                                            <button
                                                type="button"
                                                onClick={() => handleDeleteItem(item.cartItemId, item.productItemId)}
                                                aria-label={`${item.productName} 삭제`}
                                                className="cursor-pointer px-1.5 text-xs text-ink-muted transition-colors hover:text-ink"
                                            >
                                                삭제
                                            </button>
                                        </div>
                                    </li>
                                );
                            })}
                        </ul>

                        {actionError && (
                            <div className="mt-5">
                                <StatusBanner tone="error">{actionError}</StatusBanner>
                            </div>
                        )}
                    </div>

                    <aside className="lg:sticky lg:top-24 lg:self-start">
                        <div className="border border-line-strong bg-background p-6">
                            <p className="text-xs text-ink-muted">
                                결제 요약
                            </p>
                            <dl className="mt-5 space-y-3 border-b border-dashed border-ink/30 pb-5 text-sm">
                                <div className="flex items-center justify-between">
                                    <dt className="text-ink-secondary">선택 상품 수</dt>
                                    <dd className="tabular-nums text-ink">{selectedItems.length}건</dd>
                                </div>
                                <div className="flex items-center justify-between">
                                    <dt className="text-ink-secondary">배송비</dt>
                                    <dd className="text-ink">무료</dd>
                                </div>
                            </dl>
                            <div className="mt-5 flex items-baseline justify-between">
                                <span className="text-xs text-ink-secondary">
                                    결제 예정 금액
                                </span>
                                <span className="text-2xl font-bold tabular-nums text-ink">
                                    {selectedTotal.toLocaleString("ko-KR")}
                                    <span className="ml-0.5 text-sm font-medium">원</span>
                                </span>
                            </div>

                            <Button
                                variant="primary"
                                size="lg"
                                fullWidth
                                onClick={handleCheckout}
                                disabled={checkingOut || selectedItems.length === 0}
                                className="mt-6"
                            >
                                {checkingOut ? "처리 중..." : "결제하기"}
                            </Button>

                            <Link
                                href="/products"
                                className="mt-2 flex min-h-11 items-center justify-center text-sm text-ink-secondary underline underline-offset-4 hover:text-ink"
                            >
                                쇼핑 계속하기
                            </Link>
                        </div>
                    </aside>
                </div>
            )}
        </PageShell>
    );
}
