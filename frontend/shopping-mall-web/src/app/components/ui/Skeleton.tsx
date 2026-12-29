import type { ReactNode } from "react";

// 불러오는 중 자리 (규칙집 방향 A): 직각 모노크롬 면 + 깜빡임. 안쪽 칸은 `bg-surface` 로 그린다
export default function Skeleton({ className = "", children }: { className?: string; children?: ReactNode }) {
    return (
        <div role="status" aria-label="불러오는 중" className={`animate-pulse ${className}`}>
            {children}
        </div>
    );
}
