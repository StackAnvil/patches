<!-- full-pr-body -->
A partial controller download could leave the viewer missing animations until the next page load. Check the indexed definitions before caching the response. Retry incomplete documents and temporary failures within a shared 16-second budget.

I reproduced a missing llama controller and a failed sheep animation after two interrupted downloads. Both cases now pass. I checked all 937 indexed definitions across 392 pinned sample files. All 37 browser tests passed in the isolated build, including preview and export for seven gallery packs.

Created with GPT-6.3-Astra in Codex.
