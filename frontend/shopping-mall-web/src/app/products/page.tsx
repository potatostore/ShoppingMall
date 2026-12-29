'use client';

import Image from "next/image";
import Link from "next/link";
import { useEffect, useMemo, useState } from "react";
import { CLIENT_API_URL } from "@/lib/api";
import { getProductEditorialImage } from "../components/magazine/content";
import Button from "../components/ui/Button";
import EmptyState from "../components/ui/EmptyState";
import Skeleton from "../components/ui/Skeleton";
import StatusBanner from "../components/ui/StatusBanner";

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
    const [filtersOpen, setFiltersOpen] = useState<boolean>(false);
    const [result, setResult] = useState<{ query: string; data: ProductPage | null } | null>(null);
    const [attempt, setAttempt] = useState<number>(0);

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
    }, [query, attempt]);

    const loading = result?.query !== query;
    const productPage = result?.data ?? null;
    const products = productPage?.content ?? [];
    const loadFailed = !loading && result !== null && result.data === null;

    const retryLoad = () => {
        setResult(null);
        setAttempt((prev) => prev + 1);
    };

    const onFilterChange = <T,>(setter: (value: T) => void) => (value: T) => {
        setter(value);
        setPage(0);
    };

    const hasSearchFilters = keyword.trim() !== "" || minPrice !== "" || maxPrice !== "";
    const hasFilters = hasSearchFilters || sort !== "LATEST";

    const resetFilters = () => {
        setKeyword("");
        setMinPrice("");
        setMaxPrice("");
        setSort("LATEST");
        setPage(0);
    };

    return (
        <main className="mx-auto w-full max-w-6xl pb-16 pt-4 sm:px-8 sm:pt-10">
            <header className="mb-4 flex items-end justify-between gap-4 px-5 sm:mb-8 sm:px-0">
                <h1 className="font-display text-[40px] font-normal leading-[1.15] text-ink sm:text-[44px]">
                    전체 상품
                </h1>

                <div className="-mr-2 flex shrink-0 items-center gap-1">
                    <button
                        type="button"
                        aria-expanded={filtersOpen}
                        aria-controls="product-filters"
                        onClick={() => setFiltersOpen((prev) => !prev)}
                        className={`inline-flex h-11 min-w-11 cursor-pointer items-center justify-center px-2.5 text-sm text-ink underline-offset-4 hover:underline ${
                            filtersOpen || hasSearchFilters ? "underline" : ""
                        }`}
                    >
                        찾기
                    </button>

                    <label htmlFor="product-sort" className="sr-only">
                        정렬
                    </label>
                    <select
                        id="product-sort"
                        aria-label="정렬"
                        value={sort}
                        onChange={(e) => onFilterChange(setSort)(e.target.value as SortOption)}
                        className={`h-11 min-w-11 cursor-pointer appearance-none bg-transparent px-2.5 text-right text-sm text-ink underline-offset-4 hover:underline focus:outline-2 focus:outline-ink ${
                            sort !== "LATEST" ? "underline" : ""
                        }`}
                    >
                        {SORT_OPTIONS.map((opt) => (
                            <option key={opt.value} value={opt.value}>
                                {opt.label}
                            </option>
                        ))}
                    </select>
                </div>
            </header>

            {filtersOpen && (
                <section
                    id="product-filters"
                    className="mb-8 grid gap-5 border-b border-line px-5 pb-6 pt-2 sm:grid-cols-2 sm:px-0 lg:grid-cols-[1.5fr_1fr_1fr_auto]"
                >
                    <div className="flex flex-col">
                        <label htmlFor="product-keyword" className="text-xs leading-[18px] text-ink-secondary">
                            검색어
                        </label>
                        <input
                            id="product-keyword"
                            type="text"
                            placeholder="예: 울 코트"
                            value={keyword}
                            onChange={(e) => onFilterChange(setKeyword)(e.target.value)}
                            className="h-11 border-b border-line-strong bg-transparent text-base text-ink placeholder:text-ink-muted focus:outline-2 focus:outline-offset-2 focus:outline-ink"
                        />
                    </div>

                    <div className="flex flex-col">
                        <label htmlFor="product-min-price" className="text-xs leading-[18px] text-ink-secondary">
                            최소 가격
                        </label>
                        <input
                            id="product-min-price"
                            type="number"
                            min={0}
                            placeholder="0"
                            value={minPrice}
                            onChange={(e) => onFilterChange(setMinPrice)(e.target.value)}
                            className="h-11 border-b border-line-strong bg-transparent text-base tabular-nums text-ink placeholder:text-ink-muted focus:outline-2 focus:outline-offset-2 focus:outline-ink"
                        />
                    </div>

                    <div className="flex flex-col">
                        <label htmlFor="product-max-price" className="text-xs leading-[18px] text-ink-secondary">
                            최대 가격
                        </label>
                        <input
                            id="product-max-price"
                            type="number"
                            min={0}
                            placeholder="제한 없음"
                            value={maxPrice}
                            onChange={(e) => onFilterChange(setMaxPrice)(e.target.value)}
                            className="h-11 border-b border-line-strong bg-transparent text-base tabular-nums text-ink placeholder:text-ink-muted focus:outline-2 focus:outline-offset-2 focus:outline-ink"
                        />
                    </div>

                    <div className="flex items-end justify-between gap-4 lg:justify-end">
                        {productPage && (
                            <span className="pb-2.5 text-[13px] tabular-nums text-ink-secondary">
                                총 {productPage.totalElements.toLocaleString("ko-KR")}벌
                            </span>
                        )}
                        <Button
                            variant="secondary"
                            size="md"
                            onClick={resetFilters}
                            disabled={!hasFilters}
                            className="h-11"
                        >
                            초기화
                        </Button>
                    </div>
                </section>
            )}

            {loading ? (
                <Skeleton className="grid grid-cols-1 gap-y-10 sm:grid-cols-2 sm:gap-x-6 sm:gap-y-12 lg:grid-cols-3 lg:gap-x-8 lg:gap-y-14">
                    {Array.from({ length: 6 }).map((_, idx) => (
                        <div key={idx}>
                            <div className="h-[490px] w-full bg-surface sm:aspect-[3/4] sm:h-auto" />
                            <div className="px-5 pt-3.5 sm:px-0">
                                <div className="h-8 w-2/3 bg-surface" />
                                <div className="mt-2 h-4 w-1/3 bg-surface" />
                            </div>
                        </div>
                    ))}
                </Skeleton>
            ) : loadFailed ? (
                <div className="px-5 sm:px-0">
                    <StatusBanner
                        tone="error"
                        action={
                            <Button variant="secondary" size="md" onClick={retryLoad}>
                                다시 시도
                            </Button>
                        }
                    >
                        상품을 불러오지 못했습니다. 잠시 후 다시 시도해 주세요.
                    </StatusBanner>
                </div>
            ) : products.length === 0 ? (
                <div className="px-5 sm:px-0">
                    <EmptyState
                        title="조건에 맞는 상품이 없습니다."
                        description={hasFilters ? "검색 조건이나 가격 범위를 조정해 보세요." : "등록된 상품이 아직 없습니다."}
                        extra={
                            hasFilters && (
                                <div className="mt-5">
                                    <Button variant="secondary" size="md" onClick={resetFilters}>
                                        필터 초기화
                                    </Button>
                                </div>
                            )
                        }
                    />
                </div>
            ) : (
                <div className="grid grid-cols-1 gap-y-10 sm:grid-cols-2 sm:gap-x-6 sm:gap-y-12 lg:grid-cols-3 lg:gap-x-8 lg:gap-y-14">
                    {products.map((product, index) => {
                        const soldOut = product.stock <= 0;
                        const imageSrc = getProductEditorialImage(product.productId);
                        return (
                            <Link
                                key={product.productId}
                                href={`/products/${product.productId}`}
                                className="group block"
                            >
                                <div className="relative h-[490px] w-full overflow-hidden bg-surface sm:aspect-[3/4] sm:h-auto">
                                    <Image
                                        src={imageSrc}
                                        alt={product.name}
                                        fill
                                        priority={index === 0}
                                        unoptimized={imageSrc.endsWith(".svg")}
                                        sizes="(min-width: 1024px) 33vw, (min-width: 640px) 50vw, 100vw"
                                        className={`object-cover object-top transition-transform duration-500 group-hover:scale-[1.03] ${
                                            soldOut ? "opacity-55" : ""
                                        }`}
                                    />
                                    {soldOut && (
                                        <span className="absolute left-5 top-4 bg-ink px-2.5 py-1 text-[13px] leading-[18px] text-on-ink sm:left-3.5 sm:top-3.5">
                                            품절
                                        </span>
                                    )}
                                </div>
                                <div className="px-5 pt-3.5 sm:px-0 sm:pt-4">
                                    <p
                                        className={`font-display text-[30px] font-normal leading-[1.2] underline-offset-4 group-hover:underline sm:text-[28px] lg:text-[32px] ${
                                            soldOut ? "text-ink-muted" : "text-ink"
                                        }`}
                                    >
                                        {product.name}
                                    </p>
                                    <p
                                        className={`mt-1.5 text-[15px] leading-[22px] tabular-nums ${
                                            soldOut ? "text-ink-muted" : "text-ink"
                                        }`}
                                    >
                                        {product.price.toLocaleString("ko-KR")}원
                                        {soldOut ? " · 품절" : ""}
                                    </p>
                                </div>
                            </Link>
                        );
                    })}
                </div>
            )}

            {productPage && productPage.totalPages > 1 && (
                <div className="mt-14 flex items-center justify-center gap-4 border-t border-line px-5 pt-8 sm:px-0">
                    <Button
                        variant="secondary"
                        size="md"
                        onClick={() => setPage((prev) => Math.max(prev - 1, 0))}
                        disabled={page === 0 || loading}
                    >
                        이전
                    </Button>
                    <span className="text-[13px] tabular-nums text-ink-secondary">
                        {page + 1} / {productPage.totalPages}
                    </span>
                    <Button
                        variant="secondary"
                        size="md"
                        onClick={() => setPage((prev) => prev + 1)}
                        disabled={!productPage.hasNext || loading}
                    >
                        다음
                    </Button>
                </div>
            )}
        </main>
    );
}
