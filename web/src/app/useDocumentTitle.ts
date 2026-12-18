import { useEffect } from "react";
import { useText } from "@/i18n";

/**
 * Names the browser tab after what the page shows, "Strikers vs Royals · DesiCrics", and puts it back to the
 * brand when the page goes. Link previews come from the server's pages instead (proxy/src/index.js).
 */
export function useDocumentTitle(name: string | undefined) {
  const { s } = useText();
  useEffect(() => {
    if (!name) return;
    document.title = s("web_page_title", name);
    return () => {
      document.title = s("web_brand");
    };
  }, [name, s]);
}
