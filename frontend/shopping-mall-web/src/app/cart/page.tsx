'use client';

import Image from "next/image";
import Link from "next/link";
import { useEffect, useState } from "react";
import { useRouter } from "next/navigation";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import { MESSAGES } from "@/lib/messages";
import { getProductEditorialImage } from "../components/magazine/content";
import EmptyState from "../components/ui/EmptyState";
import Button from "../components/ui/Button";
import QuantityStepper from "../components/ui/QuantityStepper";
import Skeleton from "../components/ui/Skeleton";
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

function CheckboxIcon({ checked }: { checked: boolean }) {
    return (
        <span
            aria-hidden="true"
            className="flex h-5 w-5 items-center justify-center border border-ink bg-background text-on-ink transition-colors peer-checked:bg-ink peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-ink peer-disabled:border-line peer-disabled:bg-surface-strong"
        >
            {checked && (
                <svg viewBox="0 0 20 20" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
                    <path d="M4 10l4 4 8-8" />
                </svg>
            )}
        </span>
    );
}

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
        <main className="mx-auto w-full max-w-3xl px-5 pb-16 pt-3 sm:px-8 sm:pt-8">
            <header className="relative flex min-h-11 items-center justify-between">
                <Link
                    href="/products"
                    className="-ml-2.5 inline-flex h-11 min-w-11 items-center px-2.5 text-sm text-ink underline-offset-4 hover:underline"
                >
                    뒤로
                </Link>
                <h1 className="pointer-events-none absolute inset-x-12 text-center font-display text-2xl font-normal leading-[1.15] text-ink">
                    장바구니
                </h1>
                <div className="w-11" aria-hidden="true" />
            </header>

            {loading ? (
                <Skeleton className="mt-6">
                    {Array.from({ length: 2 }).map((_, idx) => (
                        <div key={idx} className="flex gap-3.5 border-t border-line py-3.5">
                            <div className="h-[130px] w-[92px] shrink-0 bg-surface" />
                            <div className="flex-1 space-y-2.5 pt-1">
                                <div className="h-5 w-2/3 bg-surface" />
                                <div className="h-4 w-1/3 bg-surface" />
                            </div>
                        </div>
                    ))}
                </Skeleton>
            ) : loadState === "unauthorized" ? (
                <div className="mt-6">
                    <EmptyState
                        title="로그인이 필요합니다."
                        description="장바구니에 담은 상품을 확인하려면 로그인해 주세요."
                        actionHref="/login"
                        actionLabel="로그인하러 가기"
                    />
                </div>
            ) : loadState === "error" ? (
                <div className="mt-6">
                    <StatusBanner
                        tone="error"
                        action={
                            <Button variant="secondary" size="md" onClick={() => window.location.reload()}>
                                다시 시도
                            </Button>
                        }
                    >
                        장바구니를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.
                    </StatusBanner>
                </div>
            ) : items.length === 0 ? (
                <div className="mt-6">
                    <EmptyState
                        title="장바구니가 비어 있습니다."
                        description="매거진이나 전체 상품에서 마음에 드는 옷을 담아 보세요."
                        actionHref="/products"
                        actionLabel="전체 상품 보기"
                    />
                </div>
            ) : (
                <div className="mt-2">
                    <div className="flex items-center">
                        <label className="-ml-3 inline-flex min-h-11 cursor-pointer items-center pr-2 text-sm text-ink">
                            <span className="flex h-11 w-11 shrink-0 items-center justify-center">
                                <input
                                    type="checkbox"
                                    checked={allChecked}
                                    onChange={toggleAll}
                                    className="peer sr-only"
                                />
                                <CheckboxIcon checked={allChecked} />
                            </span>
                            <span className="tabular-nums">
                                전체 선택 ({selectedItems.length}/{items.length})
                            </span>
                        </label>
                    </div>

                    <ul>
                        {items.map((item) => {
                            const lineTotal = item.productPrice * item.quantity;
                            const imageSrc = getProductEditorialImage(item.productItemId);
                            return (
                                <li key={item.cartItemId} className="flex items-start border-t border-line py-3.5">
                                    <label className="-ml-3 mr-1 flex h-11 w-11 shrink-0 cursor-pointer items-center justify-center">
                                        <input
                                            type="checkbox"
                                            checked={item.checked}
                                            onChange={() => toggleChecked(item.cartItemId)}
                                            aria-label={`${item.productName} 선택`}
                                            className="peer sr-only"
                                        />
                                        <CheckboxIcon checked={item.checked} />
                                    </label>

                                    <Link
                                        href={`/products/${item.productItemId}`}
                                        className="relative h-[130px] w-[92px] shrink-0 overflow-hidden bg-surface"
                                    >
                                        <Image
                                            src={imageSrc}
                                            alt={item.productName}
                                            fill
                                            unoptimized={imageSrc.endsWith(".svg")}
                                            sizes="92px"
                                            className="object-cover object-top"
                                        />
                                    </Link>

                                    <div className="min-w-0 flex-1 pl-3.5">
                                        <Link
                                            href={`/products/${item.productItemId}`}
                                            className="block font-sans text-[17px] font-medium leading-[25px] text-ink underline-offset-4 hover:underline"
                                        >
                                            {item.productName}
                                        </Link>
                                        <p className="mt-1 text-[15px] font-bold leading-[22px] tabular-nums text-ink">
                                            {lineTotal.toLocaleString("ko-KR")}원
                                        </p>

                                        <div className="mt-1.5 flex items-center justify-between gap-2">
                                            <QuantityStepper
                                                value={item.quantity}
                                                min={1}
                                                onChange={(next) => changeQuantity(item.cartItemId, next)}
                                                className="-ml-3"
                                            />
                                            <button
                                                type="button"
                                                onClick={() => handleDeleteItem(item.cartItemId, item.productItemId)}
                                                aria-label={`${item.productName} 삭제`}
                                                className="-mr-2.5 inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink underline underline-offset-4 transition-opacity hover:opacity-70"
                                            >
                                                삭제
                                            </button>
                                        </div>
                                    </div>
                                </li>
                            );
                        })}
                    </ul>

                    {actionError && (
                        <div className="mt-4">
                            <StatusBanner tone="error">{actionError}</StatusBanner>
                        </div>
                    )}

                    <section aria-label="결제 금액" className="mt-8 border-t border-ink pt-5">
                        <div className="flex items-center justify-between gap-4">
                            <p className="shrink-0 text-[13px] leading-5 text-ink">
                                결제 금액
                                <span className="block text-ink-secondary">배송비 무료</span>
                            </p>
                            <p className="font-display text-4xl font-normal leading-[1.2] tabular-nums text-ink sm:text-[44px]">
                                {selectedTotal.toLocaleString("ko-KR")}원
                            </p>
                        </div>

                        <button
                            type="button"
                            onClick={handleCheckout}
                            disabled={checkingOut || selectedItems.length === 0}
                            className="mt-5 flex h-14 w-full cursor-pointer items-center justify-center bg-ink text-base font-medium text-on-ink transition-opacity hover:opacity-90 disabled:cursor-not-allowed disabled:bg-surface disabled:text-ink-muted"
                        >
                            {checkingOut
                                ? "처리 중..."
                                : selectedItems.length > 0
                                  ? `${selectedTotal.toLocaleString("ko-KR")}원 결제하기`
                                  : "결제할 상품을 선택해 주세요"}
                        </button>
                    </section>
                </div>
            )}
        </main>
    );
}
