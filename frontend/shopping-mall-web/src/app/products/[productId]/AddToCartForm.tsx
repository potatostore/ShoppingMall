'use client';

import Link from "next/link";
import { useState, type ReactNode } from "react";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import StatusBanner from "../../components/ui/StatusBanner";

const cartApiUrl = `${CLIENT_API_URL}/carts`;

type AddToCartStatus = "idle" | "success" | "unauthorized" | "error";

export default function AddToCartForm({
    productId,
    price,
    maxStock,
    likeAction,
}: {
    productId: number;
    price: number;
    maxStock: number;
    likeAction?: ReactNode;
}) {
    const [quantity, setQuantity] = useState<number>(1);
    const [submitting, setSubmitting] = useState<boolean>(false);
    const [status, setStatus] = useState<AddToCartStatus>("idle");
    const soldOut = maxStock <= 0;

    const clamp = (next: number) => {
        if (Number.isNaN(next) || next < 1) return 1;
        if (next > maxStock) return maxStock;
        return next;
    };

    const handleAddToCart = async () => {
        if (soldOut) return;
        setSubmitting(true);
        setStatus("idle");

        try {
            const response = await authFetch(cartApiUrl, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ productId, quantity }),
            });

            if (response.status === 401) {
                setStatus("unauthorized");
                return;
            }

            if (!response.ok) {
                setStatus("error");
                return;
            }

            setStatus("success");
        } catch {
            setStatus("error");
        } finally {
            setSubmitting(false);
        }
    };

    return (
        <div className="mt-3.5">
            <div className="flex items-center justify-between gap-4">
                {!soldOut ? (
                    <div className="-ml-3 inline-flex items-center">
                        <button
                            type="button"
                            onClick={() => setQuantity(clamp(quantity - 1))}
                            disabled={quantity <= 1}
                            aria-label="수량 줄이기"
                            className="flex h-11 w-11 cursor-pointer items-center justify-center text-lg text-ink transition-opacity hover:opacity-70 disabled:cursor-not-allowed disabled:text-ink-muted/40"
                        >
                            −
                        </button>
                        <input
                            type="number"
                            min={1}
                            max={maxStock}
                            value={quantity}
                            onChange={(e) => setQuantity(clamp(Number(e.target.value)))}
                            aria-label="수량"
                            className="h-11 w-9 bg-transparent text-center text-base tabular-nums text-ink focus:outline-2 focus:outline-ink [appearance:textfield] [&::-webkit-inner-spin-button]:appearance-none [&::-webkit-outer-spin-button]:appearance-none"
                        />
                        <button
                            type="button"
                            onClick={() => setQuantity(clamp(quantity + 1))}
                            disabled={quantity >= maxStock}
                            aria-label="수량 늘리기"
                            className="flex h-11 w-11 cursor-pointer items-center justify-center text-lg text-ink transition-opacity hover:opacity-70 disabled:cursor-not-allowed disabled:text-ink-muted/40"
                        >
                            +
                        </button>
                    </div>
                ) : (
                    <span className="text-[13px] text-ink-muted">현재 품절된 상품입니다</span>
                )}

                {likeAction}
            </div>

            {!soldOut && quantity > 1 && (
                <p className="mt-1 text-[13px] tabular-nums text-ink-secondary">
                    총 {(price * quantity).toLocaleString("ko-KR")}원
                </p>
            )}

            <button
                type="button"
                onClick={handleAddToCart}
                disabled={submitting || soldOut}
                className="mt-3 flex h-14 w-full cursor-pointer items-center justify-center bg-ink text-base font-medium text-on-ink transition-opacity hover:opacity-90 disabled:cursor-not-allowed disabled:bg-surface disabled:text-ink-muted"
            >
                {soldOut ? "품절" : submitting ? "담는 중..." : "장바구니 담기"}
            </button>

            <div aria-live="polite" className="mt-4">
                {status === "success" && (
                    <StatusBanner
                        tone="success"
                        action={
                            <Link href="/cart" className="font-medium underline underline-offset-4">
                                장바구니 보기
                            </Link>
                        }
                    >
                        장바구니에 담았습니다.
                    </StatusBanner>
                )}
                {status === "unauthorized" && (
                    <StatusBanner
                        tone="neutral"
                        action={
                            <Link href="/login" className="font-medium underline underline-offset-4">
                                로그인하기
                            </Link>
                        }
                    >
                        로그인이 필요한 서비스입니다.
                    </StatusBanner>
                )}
                {status === "error" && (
                    <StatusBanner tone="error">
                        장바구니에 담지 못했습니다. 잠시 후 다시 시도해 주세요.
                    </StatusBanner>
                )}
            </div>
        </div>
    );
}
