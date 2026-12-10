import { defineDocs } from "fumadocs-mdx/macro";

export const docs = defineDocs({
  dir: "content/docs",
});

const docsClient = docs.client();

export function getDocumentContent(slug: string) {
  const content = docsClient.getPage(`${slug}.mdx`);
  if (!content) throw new Error(`Missing documentation content: ${slug}`);
  return content;
}

/** Load a page's MDX chunk in a route loader, so rendering does not suspend. */
export function preloadDocument(slug: string) {
  return getDocumentContent(slug).preload();
}
