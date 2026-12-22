import { BackCoverPage, FrontCoverPage } from "./CoverPages";
import { EditorialNotePage, IndexPage } from "./IndexPages";
import type { SpreadProps } from "./BookSpread";
import LookPage from "./LookPage";

// 모바일(세로 화면) 한 쪽
export default function Sheet({
    page,
    looks,
    isLoggedIn,
    onJump,
    staticMode = false,
    paused = false,
}: SpreadProps) {
    let content: React.ReactNode;

    switch (page) {
        case 0:
            content = <FrontCoverPage onOpen={staticMode ? undefined : () => onJump?.(2)} />;
            break;
        case 1:
            content = <BackCoverPage />;
            break;
        case 2:
            content = <IndexPage looks={looks} isLoggedIn={isLoggedIn} onJump={staticMode ? undefined : onJump} />;
            break;
        case 3:
            content = <EditorialNotePage looks={looks} onJump={staticMode ? undefined : onJump} />;
            break;
        case 4:
            content = <LookPage look={looks[0]} staticMode={staticMode} paused={paused} />;
            break;
        case 5:
            content = <LookPage look={looks[1]} staticMode={staticMode} paused={paused} />;
            break;
        case 6:
            content = <LookPage look={looks[2]} staticMode={staticMode} paused={paused} />;
            break;
        default:
            content = <LookPage look={looks[3]} isLast staticMode={staticMode} paused={paused} />;
            break;
    }

    return <div className="absolute inset-0 bg-background">{content}</div>;
}
