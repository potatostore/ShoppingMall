import type { ReactNode } from "react";

export type ReceiptLine = {
    id: string | number;
    name: string;
    unitPrice: number;
    quantity: number;
    lineTotal: number;
};

type ReceiptProps = {
    heading: string;
    badge?: string;
    meta?: { label: string; value: string }[];
    orderDate?: string;
    items: ReceiptLine[];
    totalLabel?: string;
    totalPrice: number;
    headerAction?: ReactNode;
    details?: ReactNode;
    footer?: ReactNode;
};

function getBadgeClass(badge: string): string {
    if (badge === "결제 완료") return "border border-ink bg-ink text-on-ink";
    if (badge === "취소됨" || badge === "결제 실패" || badge === "시간 만료") {
        return "border border-line bg-background text-ink-muted";
    }
    return "border border-ink bg-background text-ink";
}

export default function Receipt({
    heading,
    badge,
    meta = [],
    orderDate,
    items,
    totalLabel = "결제 금액",
    totalPrice,
    headerAction,
    details,
    footer,
}: ReceiptProps) {
    return (
        <section aria-label={heading} className="border-t border-dashed border-ink pt-4">
            <div className="flex items-start justify-between gap-4">
                <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2.5 text-[13px] leading-[22px] text-ink-secondary">
                        <h2 className="font-medium text-ink">{heading}</h2>
                        {orderDate && <span className="tabular-nums">{orderDate}</span>}
                        {meta.map((entry) => (
                            <span key={entry.label} className="tabular-nums">
                                {entry.label} {entry.value}
                            </span>
                        ))}
                    </div>
                </div>
                <div className="flex shrink-0 items-center gap-2">
                    {badge && (
                        <span className={`px-2 text-[13px] font-bold leading-[22px] whitespace-nowrap ${getBadgeClass(badge)}`}>
                            {badge}
                        </span>
                    )}
                    {headerAction}
                </div>
            </div>

            <ul className="mt-3 divide-y divide-line">
                {items.map((item) => (
                    <li key={item.id} className="flex items-baseline justify-between gap-4 py-2.5">
                        <div className="min-w-0">
                            <p className="font-sans text-[17px] font-medium leading-[25px] text-ink">
                                {item.name}
                            </p>
                            <p className="mt-0.5 text-[13px] leading-5 tabular-nums text-ink-secondary">
                                {item.unitPrice.toLocaleString("ko-KR")}원 × {item.quantity}개
                            </p>
                        </div>
                        <p className="shrink-0 text-[15px] font-bold leading-[22px] tabular-nums text-ink">
                            {item.lineTotal.toLocaleString("ko-KR")}원
                        </p>
                    </li>
                ))}
            </ul>

            <div className="mt-3 flex items-center justify-between gap-4 border-t border-dashed border-ink pt-4">
                <p className="shrink-0 text-[13px] leading-5 text-ink">
                    {totalLabel}
                    <span className="block text-ink-secondary">배송비 무료</span>
                </p>
                <p className="font-display text-4xl font-normal leading-[1.2] tabular-nums text-ink sm:text-[44px]">
                    {totalPrice.toLocaleString("ko-KR")}원
                </p>
            </div>

            {details && <div className="mt-4 pt-1">{details}</div>}

            {footer && <div className="mt-4">{footer}</div>}
        </section>
    );
}
