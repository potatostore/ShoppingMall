'use client';

import { useState } from "react";
import { MESSAGES, logServerMessage } from "@/lib/messages";
import { useRouter } from "next/navigation";
import { CLIENT_API_URL, authFetch } from "@/lib/api";
import Button from "../components/ui/Button";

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
        // 옆의 주문 정보가 길어도 버튼 글자가 세로로 쪼개지지 않게 한다
        <div className="flex flex-col items-end gap-1.5 [&_button]:whitespace-nowrap">
            {confirming ? (
                <div className="flex items-center gap-1.5">
                    <Button variant="danger" size="sm" onClick={handleCancel} disabled={submitting}>
                        {submitting ? "취소 중..." : paid ? "환불 확정" : "취소 확정"}
                    </Button>
                    <Button variant="secondary" size="sm" onClick={() => setConfirming(false)} disabled={submitting}>
                        닫기
                    </Button>
                </div>
            ) : (
                <Button variant="secondary" size="sm" onClick={() => setConfirming(true)}>
                    {paid ? "주문 취소 · 환불" : "주문 취소"}
                </Button>
            )}
            {error && <p role="alert" className="text-xs text-danger">{error}</p>}
        </div>
    );
}
