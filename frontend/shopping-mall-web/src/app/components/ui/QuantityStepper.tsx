'use client';

type QuantityStepperProps = {
    value: number;
    min?: number;
    max?: number;
    onChange: (next: number) => void;
    compact?: boolean;
};

export default function QuantityStepper({
    value,
    min = 1,
    max,
    onChange,
    compact = false,
}: QuantityStepperProps) {
    const height = compact ? "h-8" : "h-10";
    const btnWidth = compact ? "w-8" : "w-10";
    const inputWidth = compact ? "w-10" : "w-12";

    const clamp = (n: number) => {
        if (Number.isNaN(n) || n < min) return min;
        if (max !== undefined && n > max) return max;
        return n;
    };

    return (
        <div className={`inline-flex ${height} items-center border border-line bg-background`}>
            <button
                type="button"
                onClick={() => onChange(clamp(value - 1))}
                disabled={value <= min}
                aria-label="수량 감소"
                className={`flex h-full ${btnWidth} cursor-pointer items-center justify-center text-sm text-ink transition-colors hover:bg-surface disabled:cursor-not-allowed disabled:text-ink-muted/40 disabled:hover:bg-transparent`}
            >
                −
            </button>
            <input
                type="number"
                min={min}
                max={max}
                value={value}
                onChange={(e) => onChange(clamp(Number(e.target.value)))}
                aria-label="수량"
                className={`h-full ${inputWidth} border-x border-line bg-transparent text-center text-base tabular-nums sm:text-sm text-ink focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink [appearance:textfield] [&::-webkit-inner-spin-button]:appearance-none [&::-webkit-outer-spin-button]:appearance-none`}
            />
            <button
                type="button"
                onClick={() => onChange(clamp(value + 1))}
                disabled={max !== undefined && value >= max}
                aria-label="수량 증가"
                className={`flex h-full ${btnWidth} cursor-pointer items-center justify-center text-sm text-ink transition-colors hover:bg-surface disabled:cursor-not-allowed disabled:text-ink-muted/40 disabled:hover:bg-transparent`}
            >
                +
            </button>
        </div>
    );
}
