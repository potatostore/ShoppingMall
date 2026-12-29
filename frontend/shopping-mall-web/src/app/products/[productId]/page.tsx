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
    const imageSrc = getProductEditorialImage(product.productId);
    const darkPhoto = imageSrc.endsWith("look-3.jpg");
    const detailItems = product.productDetailResponseDTOList
        .map((item) => item.detail.trim())
        .filter((text) => text.length > 0);
    const metaSummary = [
        ...detailItems,
        soldOut ? "품절" : `재고 ${product.stock.toLocaleString("ko-KR")}개`,
    ].join(" · ");

    return (
        <main className="mx-auto w-full max-w-6xl pb-14 md:px-8 md:py-10">
            <nav
                aria-label="현재 위치"
                className="mb-6 hidden items-center justify-between gap-4 text-[13px] text-ink-secondary md:flex"
            >
                <Link
                    href="/products"
                    className="-ml-2.5 inline-flex h-11 min-w-11 items-center px-2.5 text-sm text-ink underline-offset-4 hover:underline"
                >
                    뒤로
                </Link>
                <div className="flex items-center gap-2 text-ink-muted">
                    <Link href="/" className="inline-flex h-11 items-center px-1 hover:text-ink">
                        매거진
                    </Link>
                    <span aria-hidden="true">/</span>
                    <Link href="/products" className="inline-flex h-11 items-center px-1 hover:text-ink">
                        전체 상품
                    </Link>
                    <span aria-hidden="true">/</span>
                    <span className="max-w-64 truncate text-ink">{product.name}</span>
                </div>
            </nav>

            <div className="grid md:grid-cols-[1.15fr_0.85fr] md:gap-14 lg:gap-20">
                <div className="relative h-[492px] w-full overflow-hidden bg-surface sm:h-[560px] md:aspect-[4/5] md:h-auto">
                    <Image
                        src={imageSrc}
                        alt={product.name}
                        fill
                        unoptimized={imageSrc.endsWith(".svg")}
                        priority
                        sizes="(min-width: 768px) 55vw, 100vw"
                        className={`object-cover object-top ${soldOut ? "opacity-60" : ""}`}
                    />
                    <Link
                        href="/products"
                        className={`absolute left-2 top-2 z-10 inline-flex h-11 min-w-11 items-center justify-center px-2.5 text-sm underline-offset-4 hover:underline md:hidden ${
                            darkPhoto ? "text-on-ink" : "text-ink"
                        }`}
                    >
                        뒤로
                    </Link>
                    {soldOut && (
                        <span className="absolute right-5 top-4 bg-ink px-2.5 py-1 text-[13px] leading-[18px] text-on-ink md:left-4 md:right-auto md:top-4">
                            품절
                        </span>
                    )}
                </div>

                <div className="px-5 pt-4 md:sticky md:top-24 md:self-start md:px-0 md:pt-2">
                    <h1 className="font-display text-[38px] font-normal leading-[1.15] text-ink sm:text-[42px]">
                        {product.name}
                    </h1>
                    <p className="mt-3 text-xl font-bold leading-7 tabular-nums text-ink">
                        {product.price.toLocaleString("ko-KR")}원
                    </p>
                    <p className="mt-1.5 text-[13px] leading-5 tabular-nums text-ink-secondary">
                        {metaSummary}
                    </p>

                    <AddToCartForm
                        productId={product.productId}
                        price={product.price}
                        maxStock={product.stock}
                        likeAction={<LikeButton productId={product.productId} />}
                    />
                </div>
            </div>
        </main>
    );
}
