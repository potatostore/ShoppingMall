import Link from "next/link";
import { cookies } from "next/headers";
import { SITE } from "@/lib/site";
import MobileNav from "./MobileNav";
import ProfileMenu from "./ProfileMenu";

export default async function Header() {
    const cookieStore = await cookies();
    const isLoggedIn = cookieStore.has("accessToken");

    return (
        <header className="sticky top-0 z-30 border-b border-line bg-background/95 backdrop-blur-sm">
            <nav className="mx-auto flex h-16 max-w-6xl items-center justify-between px-5 sm:px-8">
                <Link href="/" className="inline-flex min-h-11 items-center font-display text-[22px] font-normal text-ink">
                    {SITE.name}
                </Link>

                <div className="hidden items-center gap-6 text-sm font-medium text-ink-secondary sm:flex">
                    <Link href="/" className="inline-flex min-h-11 items-center px-1 transition-colors hover:text-ink">매거진</Link>
                    <Link href="/products" className="inline-flex min-h-11 items-center px-1 transition-colors hover:text-ink">전체 상품</Link>
                    <Link href="/cart" className="inline-flex min-h-11 items-center px-1 transition-colors hover:text-ink">장바구니</Link>
                    <Link href="/support" className="inline-flex min-h-11 items-center px-1 transition-colors hover:text-ink">고객센터</Link>
                </div>

                <div className="flex items-center gap-2.5 text-[13px] font-medium">
                    <div className="hidden sm:block">
                        {isLoggedIn ? (
                            <ProfileMenu />
                        ) : (
                            <Link
                                href="/login"
                                className="inline-flex h-11 items-center border border-line-strong bg-background px-3.5 text-xs font-medium text-ink transition-colors hover:bg-ink hover:text-on-ink"
                            >
                                로그인
                            </Link>
                        )}
                    </div>
                    <MobileNav isLoggedIn={isLoggedIn} />
                </div>
            </nav>
        </header>
    );
}
