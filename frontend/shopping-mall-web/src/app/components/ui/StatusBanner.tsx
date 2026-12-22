import type { ReactNode } from "react";

type StatusBannerProps = {
    tone?: "neutral" | "error" | "success";
    children: ReactNode;
    action?: ReactNode;
};

const TONE: Record<NonNullable<StatusBannerProps["tone"]>, string> = {
    neutral: "border-line bg-surface text-ink",
    error: "border-danger/40 bg-danger/5 text-danger",
    success: "border-line-strong bg-surface text-ink",
};

export default function StatusBanner({ tone = "neutral", children, action }: StatusBannerProps) {
    return (
        <div
            role={tone === "error" ? "alert" : "status"}
            className={`flex flex-wrap items-center justify-between gap-3 border px-4 py-3 text-sm ${TONE[tone]}`}
        >
            <div>{children}</div>
            {action && <div className="shrink-0">{action}</div>}
        </div>
    );
}
