import type { ReactNode } from "react";

type StatusBannerProps = {
    tone?: "neutral" | "error" | "success";
    children: ReactNode;
    action?: ReactNode;
};

// 직각 + 2px 왼쪽 강조선. 오류는 위험색 선과 문구(색만으로 전달하지 않는다, 규칙집 2장 6번)
const TONE: Record<NonNullable<StatusBannerProps["tone"]>, string> = {
    neutral: "border-ink bg-surface text-ink",
    error: "border-danger bg-background text-danger",
    success: "border-ink bg-surface text-ink",
};

export default function StatusBanner({ tone = "neutral", children, action }: StatusBannerProps) {
    return (
        <div
            role={tone === "error" ? "alert" : "status"}
            className={`flex flex-wrap items-center justify-between gap-3 border-l-2 px-4 py-3 text-sm leading-6 ${TONE[tone]}`}
        >
            <div>{children}</div>
            {action && <div className="shrink-0">{action}</div>}
        </div>
    );
}
