'use client';

import { useState } from "react";
import { useRouter } from "next/navigation";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import { MESSAGES, logServerMessage } from "@/lib/messages";

const orderApiUrl = `${CLIENT_API_URL}/orders`;

export default function CancelOrderButton({ orderId, paid }: { orderId: number; paid: boolean }) {
    const router = useRouter();
    const [confirming, setConfirming] = useState<boolean>(false);
    const [submitting, setSubmitting] = useState<boolean>(false);
    const [error, setError] = useState<string | null>(null);

    const handleCancel = async () => {
        setSubmitting(true);
        setError(null);
        try {
            const response = await authFetch(`${orderApiUrl}/${orderId}/cancel`, { method: "POST" });

            if (!response.ok) {
                const body = await response.json().catch(() => null);
                logServerMessage("order-cancel", body);
                setError("주문을 취소하지 못했습니다. 잠시 후 다시 시도하거나 고객센터로 문의해 주세요.");
                return;
            }

            setConfirming(false);
            router.refresh();
        } catch {
            setError(MESSAGES.network);
        } finally {
            setSubmitting(false);
        }
    };

    return (
        // 375px 화면에서도 버튼 문구가 줄바꿈으로 깨지지 않게 유지한다
        <div className="flex flex-col items-end gap-1">
            {confirming ? (
                <div className="flex items-center gap-1">
                    <button
                        type="button"
                        onClick={handleCancel}
                        disabled={submitting}
                        className="inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm font-medium text-danger underline underline-offset-4 whitespace-nowrap transition-opacity hover:opacity-70 disabled:cursor-not-allowed disabled:opacity-45"
                    >
                        {submitting ? "취소 중..." : paid ? "환불 확정" : "취소 확정"}
                    </button>
                    <button
                        type="button"
                        onClick={() => setConfirming(false)}
                        disabled={submitting}
                        className="-mr-2.5 inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink-secondary underline underline-offset-4 whitespace-nowrap transition-colors hover:text-ink disabled:cursor-not-allowed disabled:opacity-45"
                    >
                        닫기
                    </button>
                </div>
            ) : (
                <button
                    type="button"
                    onClick={() => setConfirming(true)}
                    className="-mr-2.5 inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink underline underline-offset-4 whitespace-nowrap transition-opacity hover:opacity-70"
                >
                    {paid ? "주문 취소 · 환불" : "주문 취소"}
                </button>
            )}
            {error && (
                <p role="alert" className="text-[13px] leading-5 text-danger">
                    {error}
                </p>
            )}
        </div>
    );
}
