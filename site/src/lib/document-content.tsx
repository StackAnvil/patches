import { PatchStack } from "../components/patch-stack";
import { use } from "react";
import {
  DocsBody,
  DocsDescription,
  DocsPage,
  DocsTitle,
  EditOnGitHub,
} from "fumadocs-ui/layouts/docs/page";
import mdxComponents from "fumadocs-ui/mdx";
import { stacks, patchCount, projectNames } from "../components/patch-stacks";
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
      <div className="guide-cover" data-guide={slug}>
        <DocsTitle id={title.toLowerCase().replaceAll(/\s+/gu, "-")}>{title}</DocsTitle>
        <DocsDescription>{description}</DocsDescription>
      </div>
      {slug === "projects" && (
        <figure>
          <figcaption>{patchCount} patches by project</figcaption>
          {stacks.map(({ project, patches }) => (
            <div key={project}>
              <span>{projectNames[project] ?? project}</span>
              <svg aria-hidden="true" viewBox={`0 0 ${patchCount} 10`} preserveAspectRatio="none">
                <rect width={patches.length} height="10" fill="currentColor" />
              </svg>
              <strong>{patches.length}</strong>
            </div>
          ))}
        </figure>
      )}
      <DocsBody>
        <Content components={mdxComponents} />
      </DocsBody>
      {slug === "projects" && <PatchStack />}
      <EditOnGitHub
        className="self-start"
        href={`${site.github}/edit/main/site/content/docs/${slug}.mdx`}
      >
        Improve this page
      </EditOnGitHub>
    </DocsPage>
  );
}
