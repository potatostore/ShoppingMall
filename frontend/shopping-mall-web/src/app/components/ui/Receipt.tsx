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

export default function Receipt({
    heading,
    badge,
    meta = [],
    orderDate,
    items,
    totalLabel = "합계",
    totalPrice,
    headerAction,
    details,
    footer,
}: ReceiptProps) {
    return (
        <section className="border border-line-strong bg-background p-6">
            <div className="flex items-start justify-between gap-4 border-b border-dashed border-ink/30 pb-4">
                <div>
                    <div className="flex items-center gap-2.5">
                        <h2 className="text-xs font-semibold text-ink">
                            {heading}
                        </h2>
                        {badge && (
                            <span className="border border-ink px-2 py-0.5 text-xs font-medium text-ink">
                                {badge}
                            </span>
                        )}
                    </div>
                    {meta.length > 0 && (
                        <dl className="mt-2.5 flex flex-wrap gap-x-5 gap-y-1 text-xs text-ink-secondary">
                            {meta.map((entry) => (
                                <div key={entry.label} className="flex items-center gap-1.5">
                                    <dt className="text-ink-muted">{entry.label}</dt>
                                    <dd className="tabular-nums text-ink">{entry.value}</dd>
                                </div>
                            ))}
                            {orderDate && (
                                <div className="flex items-center gap-1.5">
                                    <dt className="text-ink-muted">주문일</dt>
                                    <dd className="tabular-nums text-ink">{orderDate}</dd>
                                </div>
                            )}
                        </dl>
                    )}
                </div>
                {headerAction}
            </div>

            <ul className="divide-y divide-dashed divide-line py-2">
                {items.map((item) => (
                    <li key={item.id} className="flex items-baseline justify-between gap-4 py-3 text-sm">
                        <div className="min-w-0">
                            <p className="truncate font-medium text-ink">{item.name}</p>
                            <p className="mt-0.5 text-xs tabular-nums text-ink-muted">
                                {item.unitPrice.toLocaleString("ko-KR")}원 × {item.quantity}
                            </p>
                        </div>
                        <p className="shrink-0 text-sm font-medium tabular-nums text-ink">
                            {item.lineTotal.toLocaleString("ko-KR")}원
                        </p>
                    </li>
                ))}
            </ul>

            <div className="flex items-baseline justify-between border-t border-dashed border-ink/40 pt-4">
                <span className="text-xs font-medium text-ink-secondary">
                    {totalLabel}
                </span>
                <span className="text-xl font-bold tabular-nums text-ink">
                    {totalPrice.toLocaleString("ko-KR")}
                    <span className="ml-0.5 text-sm font-medium">원</span>
                </span>
            </div>

            {details && <div className="mt-4 border-t border-dashed border-line pt-4">{details}</div>}

            {footer && <div className="mt-5 border-t border-line pt-4">{footer}</div>}
        </section>
    );
}
