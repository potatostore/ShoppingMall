import type { InputHTMLAttributes } from "react";

type FormFieldProps = InputHTMLAttributes<HTMLInputElement> & {
    id: string;
    label: string;
    hint?: string;
};

export default function FormField({ id, label, hint, className = "", ...inputProps }: FormFieldProps) {
    return (
        <div className="flex flex-col gap-1.5">
            <label htmlFor={id} className="text-xs font-medium tracking-tight text-ink">
                {label}
            </label>
            {/* 모바일 16px(자동 확대 방지), 포커스는 2px 표시 (규칙집 3장 8번, 7장 2번) */}
            <input
                id={id}
                aria-describedby={hint ? `${id}-hint` : undefined}
                className={`h-11 border border-line bg-background px-3.5 text-base text-ink transition-colors placeholder:text-ink-muted focus:border-line-strong focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink sm:text-sm ${className}`}
                {...inputProps}
            />
            {hint && (
                <p id={`${id}-hint`} className="text-xs text-ink-muted">
                    {hint}
                </p>
            )}
        </div>
    );
}
