import Image from "next/image";
import Link from "next/link";
import { notFound } from "next/navigation";
import { SERVER_API_URL } from "@/lib/api";
import { getProductEditorialImage } from "../../components/magazine/content";
import AddToCartForm from "./AddToCartForm";
import LikeButton from "./LikeButton";

const productApiUrl = `${SERVER_API_URL}/products`;

type ProductDetail = {
    detail: string;
};

type Product = {
    productId: number;
    name: string;
    price: number;
    stock: number;
    productDetailResponseDTOList: ProductDetail[];
};

async function getProduct(productId: string): Promise<Product | null> {
    try {
        const res = await fetch(`${productApiUrl}/${productId}`, { cache: "no-store" });
        if (!res.ok) return null;
        const { data } = await res.json();
        return data;
    } catch {
        return null;
    }
}

export default async function ProductDetailPage({
    params,
}: {
    params: Promise<{ productId: string }>;
}) {
    const { productId } = await params;
    const product = await getProduct(productId);

    if (!product) {
        notFound();
    }

    const soldOut = product.stock <= 0;

    return (
        <main className="mx-auto w-full max-w-6xl px-5 py-10 sm:px-8 sm:py-14">
            <nav aria-label="현재 위치" className="mb-8 flex items-center gap-2 text-xs text-ink-muted">
                <Link href="/" className="hover:text-ink">매거진</Link>
                <span>/</span>
                <Link href="/products" className="hover:text-ink">전체 상품</Link>
                <span>/</span>
                <span className="truncate text-ink">{product.name}</span>
            </nav>

            <div className="grid gap-10 md:grid-cols-[1.15fr_0.85fr] md:gap-16">
                <div className="relative flex aspect-[4/5] w-full items-center justify-center overflow-hidden border border-line bg-surface">
                    <Image
                        src={getProductEditorialImage(product.productId)}
                        alt={product.name}
                        fill
                        unoptimized={getProductEditorialImage(product.productId).endsWith(".svg")}
                        priority
                        sizes="(min-width: 768px) 55vw, 100vw"
                        className="object-cover object-top"
                    />
                    {soldOut && (
                        <span className="absolute left-4 top-4 border border-ink bg-ink px-3 py-1 text-xs text-on-ink">
                            품절
                        </span>
                    )}
                </div>

                <div className="md:sticky md:top-24 md:self-start">
                    <p className="text-xs text-ink-muted">
                        상품 번호 {String(product.productId).padStart(4, "0")}
                    </p>
                    <h1 className="mt-2 text-2xl font-semibold tracking-tight text-ink sm:text-3xl">
                        {product.name}
                    </h1>
                    <p className="mt-4 text-2xl font-bold tabular-nums text-ink">
                        {product.price.toLocaleString("ko-KR")}
                        <span className="ml-0.5 text-base font-medium">원</span>
                    </p>
                    <p className="mt-1.5 text-xs tabular-nums text-ink-secondary">
                        {soldOut ? "품절" : `재고 ${product.stock.toLocaleString("ko-KR")}개`}
                    </p>

                    {product.productDetailResponseDTOList.length > 0 && (
                        <section className="mt-8 border-t border-line-strong pt-6">
                            <h2 className="text-xs text-ink-muted">
                                상품 정보
                            </h2>
                            <ul className="mt-3 space-y-2 text-sm leading-relaxed text-ink-secondary">
                                {product.productDetailResponseDTOList.map((detail, index) => (
                                    <li key={index} className="flex gap-2.5">
                                        <span className="text-ink-muted">—</span>
                                        <span>{detail.detail}</span>
                                    </li>
                                ))}
                            </ul>
                        </section>
                    )}

                    <div className="mt-6">
                        <LikeButton productId={product.productId} />
                    </div>

                    {!soldOut && (
                        <AddToCartForm
                            productId={product.productId}
                            price={product.price}
                            maxStock={product.stock}
                        />
                    )}
                </div>
            </div>
        </main>
    );
}
