import Image from "next/image";
import type { ReactNode } from "react";

const WIDTH = "max(100cqw, 160cqh)";

export default function Photo({
    src,
    alt,
    dark = false,
    centerX = 50,
    children,
}: {
    src: string;
    alt: string;
    dark?: boolean;
    centerX?: number;
    children?: ReactNode;
}) {
    const box = {
        width: WIDTH,
        left: `min(0px, max(calc(100cqw - ${WIDTH}), calc(${centerX}cqw - ${WIDTH} / 2)))`,
        top: `calc(50cqh - ${WIDTH} / 3.2)`,
    };

    return (
        <div
            data-photo
            className={`relative h-full w-full overflow-hidden [container-type:size] ${
                dark ? "bg-ink" : "bg-surface"
            }`}
        >
            <div className="absolute aspect-[8/5]" style={box}>
                {/* 우선 로딩은 표지만 한다. svg 는 최적화 대상이 아니라 그대로 쓴다 (규칙집 4장) */}
                <Image
                    src={src}
                    alt={alt}
                    fill
                    unoptimized={src.endsWith(".svg")}
                    sizes="(min-aspect-ratio: 1/1) 100vw, 350vw"
                    className="object-cover"
                />
                <div data-region className="absolute inset-y-0 left-1/4 w-1/2">
                    {children}
                </div>
            </div>
        </div>
    );
}
