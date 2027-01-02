import type { ButtonHTMLAttributes } from "react";

type ButtonVariant = "primary" | "secondary" | "ghost" | "danger";
type ButtonSize = "sm" | "md" | "lg";

type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & {
    variant?: ButtonVariant;
    size?: ButtonSize;
    fullWidth?: boolean;
};

const VARIANT: Record<ButtonVariant, string> = {
    primary: "border border-ink bg-ink text-on-ink hover:bg-ink/85",
    secondary: "border border-line-strong bg-background text-ink hover:bg-surface",
    ghost: "border border-transparent bg-transparent text-ink-secondary hover:text-ink",
    danger: "border border-line bg-background text-danger hover:border-danger hover:bg-danger/5",
};

const SIZE: Record<ButtonSize, string> = {
    sm: "h-9 px-3.5 text-xs",
    md: "h-11 px-5 text-sm",
    lg: "h-14 px-6 text-base",
};

export default function Button({
    variant = "primary",
    size = "md",
    fullWidth = false,
    className = "",
    type = "button",
    ...props
}: ButtonProps) {
    return (
        <button
            type={type}
            className={`inline-flex cursor-pointer items-center justify-center gap-2 font-medium tracking-tight transition-colors disabled:cursor-not-allowed disabled:opacity-45 ${VARIANT[variant]} ${SIZE[size]} ${fullWidth ? "w-full" : ""} ${className}`}
            {...props}
        />
    );
}
