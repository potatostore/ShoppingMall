import { BackCoverPage, FrontCoverPage } from "./CoverPages";
import { EditorialNotePage, IndexPage } from "./IndexPages";
import type { Look } from "./content";
import LookPage from "./LookPage";

export type SpreadProps = {
    page: number;
    looks: Look[];
    isLoggedIn: boolean;
    onJump?: (page: number) => void;
    staticMode?: boolean;
    paused?: boolean;
};

// 데스크톱 펼침면 (좌·우 2쪽)
export default function BookSpread({
    page,
    looks,
    isLoggedIn,
    onJump,
    staticMode = false,
    paused = false,
}: SpreadProps) {
    let left: React.ReactNode;
    let right: React.ReactNode;

    if (page === 0) {
        left = <BackCoverPage />;
        right = <FrontCoverPage onOpen={staticMode ? undefined : () => onJump?.(2)} />;
    } else if (page === 2) {
        left = <IndexPage looks={looks} isLoggedIn={isLoggedIn} onJump={staticMode ? undefined : onJump} />;
        right = <EditorialNotePage looks={looks} onJump={staticMode ? undefined : onJump} />;
    } else if (page === 4) {
        left = <LookPage look={looks[0]} staticMode={staticMode} paused={paused} />;
        right = <LookPage look={looks[1]} staticMode={staticMode} paused={paused} />;
    } else {
        left = <LookPage look={looks[2]} staticMode={staticMode} paused={paused} />;
        right = <LookPage look={looks[3]} isLast staticMode={staticMode} paused={paused} />;
    }

    return (
        <div className="absolute inset-0 grid grid-cols-2 bg-background">
            <div className="relative h-full w-full overflow-hidden">{left}</div>
            <div className="relative h-full w-full overflow-hidden">{right}</div>
            <div
                aria-hidden="true"
                className="book-spine pointer-events-none absolute inset-y-0 left-1/2 z-[15] w-20 -translate-x-1/2"
            />
        </div>
    );
}
