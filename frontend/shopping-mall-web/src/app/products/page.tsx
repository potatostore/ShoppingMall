'use client';

import Image from "next/image";
import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import { CLIENT_API_URL } from "@/lib/api";
import { getProductEditorialImage } from "../components/magazine/content";
import Button from "../components/ui/Button";
import EmptyState from "../components/ui/EmptyState";
import PageShell from "../components/ui/PageShell";

const productApiUrl = `${CLIENT_API_URL}/products`;
const PAGE_SIZE = 20;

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

type ProductPage = {
    content: Product[];
    page: number;
    size: number;
    totalElements: number;
    totalPages: number;
    hasNext: boolean;
};

type SortOption = "LATEST" | "NAME" | "PRICE_ASC" | "PRICE_DESC";

const SORT_OPTIONS: { value: SortOption; label: string }[] = [
    { value: "LATEST", label: "최신순" },
    { value: "NAME", label: "이름순" },
    { value: "PRICE_ASC", label: "가격 낮은 순" },
    { value: "PRICE_DESC", label: "가격 높은 순" },
];

export default function ProductPage() {
    const [keyword, setKeyword] = useState<string>("");
    const [minPrice, setMinPrice] = useState<string>("");
    const [maxPrice, setMaxPrice] = useState<string>("");
    const [sort, setSort] = useState<SortOption>("LATEST");
    const [page, setPage] = useState<number>(0);
    const [result, setResult] = useState<{ query: string; data: ProductPage | null } | null>(null);

    const query = useMemo(() => {
        const params = new URLSearchParams({ sort, page: String(page), size: String(PAGE_SIZE) });
        if (keyword.trim() !== "") params.set("keyword", keyword.trim());
        if (minPrice !== "") params.set("minPrice", minPrice);
        if (maxPrice !== "") params.set("maxPrice", maxPrice);
        return params.toString();
    }, [keyword, minPrice, maxPrice, sort, page]);

    useEffect(() => {
        let cancelled = false;
        const timer = setTimeout(async () => {
            try {
                const res = await fetch(`${productApiUrl}?${query}`);
                const body = await res.json();
                if (!cancelled) {
                    setResult({ query, data: res.ok ? body?.data ?? null : null });
                }
            } catch {
                if (!cancelled) {
                    setResult({ query, data: null });
                }
            }
        }, 250);

        return () => {
            cancelled = true;
            clearTimeout(timer);
        };
    }, [query]);

    const loading = result?.query !== query;
    const productPage = result?.data ?? null;
    const products = productPage?.content ?? [];

    const onFilterChange = <T,>(setter: (value: T) => void) => (value: T) => {
        setter(value);
        setPage(0);
    };

    const hasFilters = keyword.trim() !== "" || minPrice !== "" || maxPrice !== "" || sort !== "LATEST";

    const resetFilters = () => {
        setKeyword("");
        setMinPrice("");
        setMaxPrice("");
        setSort("LATEST");
        setPage(0);
    };

    return (
        <PageShell
            eyebrow="쇼핑"
            title="전체 상품"
            actions={
                productPage && (
                    <span className="text-xs tabular-nums text-ink-muted">
                        {productPage.totalElements.toLocaleString("ko-KR")} ITEMS
                    </span>
                )
            }
        >
            <section className="mb-10 grid gap-3 border-b border-line pb-6 sm:grid-cols-2 lg:grid-cols-[1.5fr_1fr_1fr_1fr_auto]">
                <div className="flex flex-col gap-1.5">
                    <label htmlFor="product-keyword" className="text-xs text-ink-muted">
                        검색
                    </label>
                    <input
                        id="product-keyword"
                        type="text"
                        placeholder="예: 울 코트"
                        value={keyword}
                        onChange={(e) => onFilterChange(setKeyword)(e.target.value)}
                        className="h-11 border border-line bg-background px-3 text-base sm:text-sm text-ink placeholder:text-ink-muted focus:border-line-strong focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink"
                    />
                </div>

                <div className="flex flex-col gap-1.5">
                    <label htmlFor="product-min-price" className="text-xs text-ink-muted">
                        최소 가격
                    </label>
                    <input
                        id="product-min-price"
                        type="number"
                        min={0}
                        placeholder="0"
                        value={minPrice}
                        onChange={(e) => onFilterChange(setMinPrice)(e.target.value)}
                        className="h-11 border border-line bg-background px-3 text-base sm:text-sm tabular-nums text-ink placeholder:text-ink-muted focus:border-line-strong focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink"
                    />
                </div>

                <div className="flex flex-col gap-1.5">
                    <label htmlFor="product-max-price" className="text-xs text-ink-muted">
                        최대 가격
                    </label>
                    <input
                        id="product-max-price"
                        type="number"
                        min={0}
                        placeholder="제한 없음"
                        value={maxPrice}
                        onChange={(e) => onFilterChange(setMaxPrice)(e.target.value)}
                        className="h-11 border border-line bg-background px-3 text-base sm:text-sm tabular-nums text-ink placeholder:text-ink-muted focus:border-line-strong focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink"
                    />
                </div>

                <div className="flex flex-col gap-1.5">
                    <label htmlFor="product-sort" className="text-xs text-ink-muted">
                        정렬
                    </label>
                    <select
                        id="product-sort"
                        value={sort}
                        onChange={(e) => onFilterChange(setSort)(e.target.value as SortOption)}
                        className="h-11 border border-line bg-background px-3 text-base sm:text-sm text-ink focus:border-line-strong focus:outline-2 focus:outline-offset-[-1px] focus:outline-ink"
                    >
                        {SORT_OPTIONS.map((opt) => (
                            <option key={opt.value} value={opt.value}>
                                {opt.label}
                            </option>
                        ))}
                    </select>
                </div>

                <div className="flex items-end">
                    <Button
                        variant="secondary"
                        size="md"
                        onClick={resetFilters}
                        disabled={!hasFilters}
                        className="h-11 w-full lg:w-auto"
                    >
                        초기화
                    </Button>
                </div>
            </section>

            {loading ? (
                <div className="grid grid-cols-2 gap-x-5 gap-y-10 sm:grid-cols-3 lg:grid-cols-4">
                    {Array.from({ length: 8 }).map((_, idx) => (
                        <div key={idx} className="animate-pulse">
                            <div className="aspect-[3/4] w-full bg-surface" />
                            <div className="mt-3 h-4 w-3/4 bg-surface" />
                            <div className="mt-2 h-3.5 w-1/3 bg-surface" />
                        </div>
                    ))}
                </div>
            ) : products.length === 0 ? (
                <EmptyState
                    title="조건에 맞는 상품이 없습니다."
                    description={hasFilters ? "검색 조건이나 가격 범위를 조정해 보세요." : "등록된 상품이 아직 없습니다."}
                    extra={
                        hasFilters && (
                            <div className="mt-5">
                                <Button variant="secondary" size="sm" onClick={resetFilters}>
                                    필터 초기화
                                </Button>
                            </div>
                        )
                    }
                />
            ) : (
                <div className="grid grid-cols-2 gap-x-5 gap-y-10 sm:grid-cols-3 lg:grid-cols-4">
                    {products.map((product) => {
                        const soldOut = product.stock <= 0;
                        return (
                            <Link
                                key={product.productId}
                                href={`/products/${product.productId}`}
                                className="group block"
                            >
                                <div className="relative flex aspect-[3/4] w-full items-center justify-center overflow-hidden border border-line bg-surface transition-colors group-hover:border-line-strong">
                                    <Image
                                        src={getProductEditorialImage(product.productId)}
                                        alt={product.name}
                                        fill
                                        unoptimized={getProductEditorialImage(product.productId).endsWith(".svg")}
                                        sizes="(min-width: 1024px) 25vw, 50vw"
                                        className="object-cover object-top transition-transform duration-500 group-hover:scale-105"
                                    />
                                    <span className="absolute bottom-2.5 left-2.5 bg-background/90 px-2 py-0.5 text-xs text-ink">
                                        NO.{String(product.productId).padStart(2, "0")}
                                    </span>
                                    {soldOut && (
                                        <span className="absolute left-2.5 top-2.5 border border-ink bg-ink px-2 py-0.5 text-xs text-on-ink">
                                            품절
                                        </span>
                                    )}
                                </div>
                                <div className="mt-3 flex items-baseline justify-between gap-2">
                                    <p className="truncate text-sm font-medium text-ink group-hover:underline group-hover:underline-offset-4">
                                        {product.name}
                                    </p>
                                </div>
                                <p className="mt-1 text-xs tabular-nums text-ink-secondary">
                                    {product.price.toLocaleString("ko-KR")}원
                                </p>
                            </Link>
                        );
                    })}
                </div>
            )}

            {productPage && productPage.totalPages > 1 && (
                <div className="mt-14 flex items-center justify-center gap-4 border-t border-line pt-8">
                    <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => setPage((prev) => Math.max(prev - 1, 0))}
                        disabled={page === 0 || loading}
                    >
                        이전
                    </Button>
                    <span className="text-xs tabular-nums text-ink-secondary">
                        {page + 1} / {productPage.totalPages}
                    </span>
                    <Button
                        variant="secondary"
                        size="sm"
                        onClick={() => setPage((prev) => prev + 1)}
                        disabled={!productPage.hasNext || loading}
                    >
                        다음
                    </Button>
                </div>
            )}
        </PageShell>
    );
}
