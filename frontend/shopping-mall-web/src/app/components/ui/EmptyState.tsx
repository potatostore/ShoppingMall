import type { ReactNode } from "react";
import ActionLink from "./ActionLink";

type EmptyStateProps = {
    title: string;
    description?: string;
    actionHref?: string;
    actionLabel?: string;
    secondaryHref?: string;
    secondaryLabel?: string;
    extra?: ReactNode;
};

// 내용이 없을 때: 무엇이 없는지(명조 제목) + 다음에 할 일(설명) + 행동 버튼 (규칙집 5장 7번, 8장)
export default function EmptyState({
    title,
    description,
    actionHref,
    actionLabel,
    secondaryHref,
    secondaryLabel,
    extra,
}: EmptyStateProps) {
    const hasPrimary = Boolean(actionHref && actionLabel);
    const hasSecondary = Boolean(secondaryHref && secondaryLabel);

    return (
        <div className="bg-surface px-5 py-14 text-center">
            <p className="font-display text-2xl font-normal leading-[1.35] text-ink">{title}</p>
            {description && <p className="mx-auto mt-3 max-w-sm text-[15px] leading-6 text-ink-secondary">{description}</p>}
            {(hasPrimary || hasSecondary) && (
                <div className="mt-8 flex flex-col items-center justify-center gap-3 sm:flex-row">
                    {hasPrimary && (
                        <ActionLink href={actionHref!} className="w-full sm:w-auto sm:min-w-52">
                            {actionLabel}
                        </ActionLink>
                    )}
                    {hasSecondary && (
                        <ActionLink href={secondaryHref!} variant="secondary" className="w-full sm:w-auto">
                            {secondaryLabel}
                        </ActionLink>
                    )}
                </div>
            )}
            {extra}
        </div>
    );
}
