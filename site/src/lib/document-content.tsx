import { use } from "react";
import {
  DocsBody,
  DocsDescription,
  DocsPage,
  DocsTitle,
  EditOnGitHub,
} from "fumadocs-ui/layouts/docs/page";
import mdxComponents from "fumadocs-ui/mdx";
import { getDocumentContent as getContent } from "./collections";
import { site, type PageMetadata } from "./site";

export function DocumentDetails({ slug }: { slug: string }) {
  const Content = getContent(slug).body;
  return (
    <DocsBody>
      <Content components={mdxComponents} />
    </DocsBody>
  );
}

export function DocumentContent({ slug, title, description }: PageMetadata & { slug: string }) {
  const content = getContent(slug);
  const { toc } = use(content.load());
  const Content = content.body;
  return (
    <DocsPage
      toc={toc}
      tableOfContent={{ container: { role: "navigation", "aria-labelledby": "toc-title" } }}
      tableOfContentPopover={{ container: { role: "navigation", "aria-label": "On this page" } }}
    >
      <DocsTitle id={title.toLowerCase().replaceAll(/\s+/gu, "-")}>{title}</DocsTitle>
      <DocsDescription>{description}</DocsDescription>
      <DocsBody>
        <Content components={mdxComponents} />
      </DocsBody>
      <EditOnGitHub
        className="self-start"
        href={`${site.github}/edit/main/site/content/docs/${slug}.mdx`}
      >
        Improve this page
      </EditOnGitHub>
    </DocsPage>
  );
}
