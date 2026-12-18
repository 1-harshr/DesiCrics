import { useState } from "react";
import { Link } from "react-router";
import { GhostButton, Icon, PrimaryButton } from "@/designsystem/components";
import { useText } from "@/i18n";
import styles from "./GetApp.module.css";

export const playStoreUrl = import.meta.env.VITE_PLAY_STORE_URL || "https://play.google.com/store/apps/details?id=com.harsh.desicrics";
const dismissedKey = "desicrics.getAppDismissed";

/**
 * iPhone and iPad, where the app can't be installed: it's Android only, so the Play Store link is left out.
 * iPadOS reports itself as a Mac, so a Mac with a touch screen counts too.
 */
export function isAppleMobile(nav: Pick<Navigator, "userAgent" | "maxTouchPoints"> = navigator): boolean {
  return /iPhone|iPad|iPod/.test(nav.userAgent) || (/Macintosh/.test(nav.userAgent) && nav.maxTouchPoints > 1);
}

function readDismissed(): boolean {
  try {
    return localStorage.getItem(dismissedKey) === "1";
  } catch {
    return false;
  }
}

/** Once per browser: for anyone who wants to do more than watch. Not on iPhone and iPad, which can't install it. */
export function GetAppBanner() {
  const { s } = useText();
  const [dismissed, setDismissed] = useState(readDismissed);
  if (dismissed || isAppleMobile()) return null;
  const dismiss = () => {
    setDismissed(true);
    try {
      localStorage.setItem(dismissedKey, "1");
    } catch {
      // Storage blocked: hidden for this visit only.
    }
  };
  return (
    <aside className={styles.banner}>
      <img src={`${import.meta.env.BASE_URL}icon.svg`} alt="" className={styles.bannerIcon} />
      <div className={styles.bannerText}>
        <div className={styles.bannerTitle}>{s("web_get_app_title")}</div>
        <p className={styles.bannerBody}>{s("web_get_app_body")}</p>
        <div className={styles.bannerActions}>
          <PrimaryButton href={playStoreUrl} trailingIcon="north_east">
            {s("web_get_app_action")}
          </PrimaryButton>
          <GhostButton onClick={dismiss}>{s("web_get_app_dismiss")}</GhostButton>
        </div>
      </div>
    </aside>
  );
}

/** The bar above every page: the brand on phones (the rail has it from 720px) and a way to the app, on Android. */
export function TopBar() {
  const { s } = useText();
  return (
    <header className={styles.top}>
      <Link to="/" className={styles.brand}>
        <img src={`${import.meta.env.BASE_URL}icon.svg`} alt="" />
        <span>{s("web_brand")}</span>
      </Link>
      {!isAppleMobile() && (
        <a href={playStoreUrl} target="_blank" rel="noreferrer" className={styles.topLink}>
          {s("web_get_app_action")}
          <Icon name="north_east" size={18} />
        </a>
      )}
    </header>
  );
}
