'use client';

import Link from "next/link";
import { useState } from "react";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import Button from "../../components/ui/Button";
import QuantityStepper from "../../components/ui/QuantityStepper";
import StatusBanner from "../../components/ui/StatusBanner";

const cartApiUrl = `${CLIENT_API_URL}/carts`;

type AddToCartStatus = "idle" | "success" | "unauthorized" | "error";

export default function AddToCartForm({
    productId,
    price,
    maxStock,
}: {
    productId: number;
    price: number;
    maxStock: number;
}) {
    const [quantity, setQuantity] = useState<number>(1);
    const [submitting, setSubmitting] = useState<boolean>(false);
    const [status, setStatus] = useState<AddToCartStatus>("idle");

    const handleAddToCart = async () => {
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
        <div className="mt-8 border-t border-line pt-6">
            <div className="flex items-center justify-between">
                <span className="text-xs font-medium text-ink-secondary">
                    수량
                </span>
                <QuantityStepper value={quantity} min={1} max={maxStock} onChange={setQuantity} />
            </div>

            <div className="mt-6 flex items-baseline justify-between border-t border-line pt-5">
                <span className="text-xs text-ink-secondary">
                    총 상품 금액
                </span>
                <span className="text-2xl font-bold tabular-nums text-ink">
                    {(price * quantity).toLocaleString("ko-KR")}
                    <span className="ml-0.5 text-base font-medium">원</span>
                </span>
            </div>

            <Button
                variant="primary"
                size="lg"
                fullWidth
                onClick={handleAddToCart}
                disabled={submitting}
                className="mt-6"
            >
                {submitting ? "담는 중..." : "장바구니 담기"}
            </Button>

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
