'use client';

import React, { useEffect, useState } from "react";

const TOSS_CLIENT_KEY =
    process.env.NEXT_PUBLIC_TOSS_CLIENT_KEY ?? "test_ck_DpexMgkW36xxbXXGBwoMrGbR5ozO";

declare global {
    interface Window {
        TossPayments?: (clientKey: string) => {
            requestPayment: (method: string, params: Record<string, unknown>) => Promise<void>;
        };
    }
}

export default function TossTestPage() {
    const [orderId, setOrderId] = useState<string>("");
    const [orderName, setOrderName] = useState<string>("테스트 주문");
    const [amount, setAmount] = useState<string>("");
    const [sdkReady, setSdkReady] = useState<boolean>(
        () => typeof window !== "undefined" && Boolean(window.TossPayments)
    );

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

    const handlePay = async () => {
        if (!window.TossPayments) {
            alert("Toss SDK가 아직 로드되지 않았습니다.");
            return;
        }
        if (!orderId || !amount) {
            alert("orderUid와 amount를 입력해 주세요.");
            return;
        }

        const tossPayments = window.TossPayments(TOSS_CLIENT_KEY);

        try {
            await tossPayments.requestPayment("카드", {
                amount: Number(amount),
                orderId,
                orderName,
                successUrl: `${window.location.origin}/toss-test/result`,
                failUrl: `${window.location.origin}/toss-test/result`,
                customerName: "test-customer",
            });
        } catch (error) {
            console.error("Toss 결제 요청 실패", error);
        }
    };

    return (
        <div className="mx-auto max-w-md px-6 py-10">
            <h1 className="text-lg font-semibold">Toss 결제 테스트 (개발용)</h1>
            <p className="mt-2 text-xs text-ink-secondary">
                백엔드 주문 생성 응답의 orderUid와 amount(totalOrderPrice)를 입력합니다.
            </p>
            <div className="mt-6 flex flex-col gap-4 text-sm">
                <label className="flex flex-col gap-1">
                    <span className="text-xs font-medium">orderUid</span>
                    <input
                        className="h-10 border border-line px-3"
                        value={orderId}
                        onChange={(e) => setOrderId(e.target.value)}
                        placeholder="예: 384719205613"
                    />
                </label>
                <label className="flex flex-col gap-1">
                    <span className="text-xs font-medium">orderName</span>
                    <input
                        className="h-10 border border-line px-3"
                        value={orderName}
                        onChange={(e) => setOrderName(e.target.value)}
                    />
                </label>
                <label className="flex flex-col gap-1">
                    <span className="text-xs font-medium">amount</span>
                    <input
                        className="h-10 border border-line px-3"
                        value={amount}
                        onChange={(e) => setAmount(e.target.value)}
                        placeholder="예: 30000"
                    />
                </label>
                <button
                    type="button"
                    onClick={handlePay}
                    disabled={!sdkReady}
                    className="h-11 bg-ink text-white disabled:opacity-45"
                >
                    {sdkReady ? "테스트 결제 진행" : "SDK 로딩 중..."}
                </button>
            </div>
        </div>
    );
}
