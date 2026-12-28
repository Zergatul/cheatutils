import * as FallbackLoader from '/fallback-loader.js'
import { getComponent, withCss } from '/components/Loader.js'
import { BlockRenderingCanvas } from './BlockRenderer.js'
import { formatCodeResponse } from '/components/MonacoEditor.js'
import * as http from '/http.js'
import { components } from '../../components.js'
import { SearchSession } from '../../common/SearchSession.js'
import { useIncrementalSearch } from '../../common/IncrementalSearch.js'

const { ref, nextTick, onMounted, onUnmounted } = await FallbackLoader.vue();

const blockInfoPromise = http.get('/api/block-info').then(blocksList => {
    const blocksMap = {};
    blocksList.forEach(b => blocksMap[b.id] = b);
    return {
        blocksList: blocksList,
        blocksMap: blocksMap
    }
});

export function createComponent(template) {
    const args = {
        template: template,
        components: {
            EspLineSettings: getComponent('esp/EspLineSettings')
        },
        setup() {
            const root = ref(null);
            const state = ref('list');
            const search = ref('');
            const blocksList = ref(null);
            const blocksMap = ref(null);
            const blocksConfigList = ref(null);
            const blocksConfigMap = ref(null);
            const selectedConfig = ref(null);
            const selectConfigBlocksSnapshot = ref(null);
            const blockListFiltered = ref(null);
            const showRefs = ref(false);
            const refs = ref(null);
            const code = ref(null);

            const blockListDiv1 = ref(null);
            const blockListDiv2 = ref(null);
            const visibleItems = ref([]);
            const session = new SearchSession(blocksList, (block, query) => {
                if (query == '') {
                    return true;
                }
                if (block.name != null) {
                    let name = block.name.toLocaleLowerCase();
                    if (name.indexOf(query) >= 0) {
                        return true;
                    }
                }
                if (block.id != null) {
                    let id = block.id.toLocaleLowerCase();
                    if (id.indexOf(query) >= 0) {
                        return true;
                    }
                }
                return false;
            });

            const restartAddNewSearch = useIncrementalSearch({
                queryRef: search,
                itemsRef: visibleItems,
                scrollRootRef: blockListDiv1,
                session,
                onNewItemsAdded: () => nextTick(() => setupObserver()),
                batchSize: 20
            });

            const restartEditGroupSearch = useIncrementalSearch({
                queryRef: search,
                itemsRef: visibleItems,
                scrollRootRef: blockListDiv2,
                session,
                onNewItemsAdded: () => nextTick(() => setupObserver()),
                batchSize: 20
            });

            const blockRenderingKey = 'disableBlockRendering';
            const disableBlockRendering = ref(localStorage.getItem(blockRenderingKey) != null);
            const toggleBlockRendering = () => {
                if (disableBlockRendering.value) {
                    localStorage.removeItem(blockRenderingKey);
                } else {
                    localStorage.setItem(blockRenderingKey, '1');
                }
                location.reload();
            };

            const backToList = () => {
                state.value = 'list';
                blocksConfigList.value.forEach(config => {
                    config.expanded = false;
                });

                nextTick(() => setupObserver());
            };

            const backToEdit = () => {
                state.value = 'edit';
            };

            const filterBlockList = () => {
                let searchLower = search.value.toLocaleLowerCase();
                blockListFiltered.value = blocksList.value.filter(block => {
                    if (block.name != null) {
                        let name = block.name.toLocaleLowerCase();
                        if (name.indexOf(searchLower) >= 0) {
                            return true;
                        }
                    }
                    if (block.id != null) {
                        let id = block.id.toLocaleLowerCase();
                        if (id.indexOf(searchLower) >= 0) {
                            return true;
                        }
                    }
                    return false;
                });

                nextTick(() => setupObserver());
            };

            const openAdd = () => {
                state.value = 'add';
                search.value = '';
                restartAddNewSearch();
            };

            const openEdit = id => {
                state.value = 'edit';
                if (blocksConfigMap.value[id]) {
                    selectedConfig.value = blocksConfigMap.value[id];
                    selectedConfig.value.expanded = false;
                    showRefs.value = false;
                    code.value = selectedConfig.value.code;
                } else {
                    selectedConfig.value = null;
                    http.post('/api/blocks', id).then(response => {
                        selectedConfig.value = response;
                        blocksConfigList.value.push(selectedConfig.value);
                        blocksConfigMap.value[id] = selectedConfig.value;
                        showRefs.value = false;
                        code.value = null;
                    });
                }
            };

            const editGroup = () => {
                state.value = 'edit-group';
                selectConfigBlocksSnapshot.value = [...selectedConfig.value.blocks];
                restartEditGroupSearch();
            };

            const remove = () => {
                if (selectedConfig.value) {
                    http.delete('/api/blocks/' + encodeURIComponent(getEntryKey(selectedConfig.value.blocks))).then(() => {
                        blocksConfigList.value = blocksConfigList.value.filter(c => c != selectedConfig.value);
                        selectedConfig.value.blocks.forEach(id => {
                            delete blocksConfigMap.value[id];
                        })
                        selectedConfig.value = null;
                        backToList();
                    });
                }
            };

            const removeByBlocks = blocks => {
                http.delete('/api/blocks/' + encodeURIComponent(getEntryKey(blocks))).then(() => {
                    blocksConfigList.value = blocksConfigList.value.filter(b => !b.blocks.includes(blocks[0]));
                    blocks.forEach(id => {
                        delete blocksConfigMap.value[id];
                    });
                });
            };

            const rescan = () => {
                http.post('/api/rescan-chunks');
            };

            const getEntryKey = blocks => blocks.join(';');

            const update = config => updateByBlocksKey(config.blocks, config);

            const updateByBlocksKey = (blocks, config) => {
                if (config.tracerMaxDistance === '') {
                    config.tracerMaxDistance = null;
                }
                if (config.boundingBoxMaxDistance === '') {
                    config.boundingBoxMaxDistance = null;
                }
                return http.put('/api/blocks/' + encodeURIComponent(getEntryKey(blocks)), config);
            };

            const expandGroup = config => {
                config.expanded = !config.expanded;

                // currentScrollable can't be null here
                const oldItems = [...getChildrenToObserve()];
                nextTick(() => {
                    for (let item of getChildrenToObserve()) {
                        if (!oldItems.includes(item)) {
                            observer.observe(item);
                        }
                    }
                });
            };

            const groupEditShouldShowCheckbox = block => {
                return blocksConfigMap.value[block.id] == null || blocksConfigMap.value[block.id] == selectedConfig.value;
            };

            const groupEditGetCheckboxSelected = block => {
                return blocksConfigMap.value[block.id] == selectedConfig.value;
            };

            // below approach is not perfect, but we don't want to overcomplicate web UI code handling over localhost
            // when user performs clicks manually, the worst he can do is quickly check/uncheck checkbox
            // this case is handled correctly
            let updateGroupPending = false;
            let queuedGroupUpdate = false;
            const updateGroup = async () => {
                if (updateGroupPending) {
                    queuedGroupUpdate = true;
                    return;
                }

                updateGroupPending = true;
                try {
                    const updatedConfig = await updateByBlocksKey(selectConfigBlocksSnapshot.value, selectedConfig.value);
                    selectConfigBlocksSnapshot.value = updatedConfig.blocks;
                } finally {
                    updateGroupPending = false;
                    if (queuedGroupUpdate) {
                        queuedGroupUpdate = false;
                        nextTick(updateGroup);
                    }
                }
            }

            const groupEditSetCheckboxSelected = async (block, event) => {
                if (event.target.checked) {
                    if (selectedConfig.value.blocks.some(id => id == block.id)) {
                        return;
                    }
                    selectedConfig.value.blocks.push(block.id);
                    blocksConfigMap.value[block.id] = selectedConfig.value;
                } else {
                    selectedConfig.value.blocks = selectedConfig.value.blocks.filter(id => id != block.id);
                    delete blocksConfigMap.value[block.id];
                }

                await updateGroup();
            };

            const groupEditIsCheckboxDisabled = block => {
                return selectedConfig.value.blocks.length == 1 && groupEditGetCheckboxSelected(block);
            };

            const showApiRef = () => {
                if (showRefs.value) {
                    showRefs.value = false;
                } else {
                    if (refs.value) {
                        showRefs.value = true;
                    } else {
                        http.get('/api/scripts-doc/BLOCK_ESP').then(response => {
                            showRefs.value = true;
                            refs.value = response;
                        });
                    }
                }
            };

            const saveCode = () => {
                const config = selectedConfig.value;
                const newCode = code.value;
                http.post('/api/block-esp-code', {
                    blocks: config.blocks,
                    code: newCode
                }).then(response => {
                    if (response.ok) {
                        config.code = newCode;
                        alert('Saved');
                    } else {
                        alert(formatCodeResponse(response));
                    }
                }, error => {
                    alert(error.response);
                });
            };

            let observer = null;
            let currentScrollable = null;

            const getChildrenToObserve = () => {
                return currentScrollable.querySelectorAll(':scope > table > tr');
            };

            const removeObserver = () => {
                if (observer != null) {
                    observer.disconnect();
                    observer = null;
                }
            };

            const renderer = new BlockRenderingCanvas();

            const setupObserver = () => {
                removeObserver();

                if (disableBlockRendering.value) {
                    return;
                }

                blockInfoPromise.then(async () => {
                    // If the config loaded first, Vue still needs to render the list after blocksMap is set.
                    await nextTick();
                    if (!root.value) {
                        return;
                    }

                    currentScrollable = root.value.querySelector('div.block-list');
                    if (currentScrollable == null) {
                        console.error('Cannot find list to initialize observer');
                        return;
                    }

                    observer = new IntersectionObserver(entries => {
                        entries.forEach(entry => {
                            if (entry.isIntersecting) {
                                const id = entry.target.getAttribute('data-id');
                                renderer.createCanvas(entry.target.querySelector('div.canvas'), id);
                            } else {
                                renderer.deleteCanvas(entry.target.querySelector('div.canvas'));
                            }
                        });
                      }, {
                        root: currentScrollable,
                        threshold: .5
                    });

                    for (let item of getChildrenToObserve()) {
                        observer.observe(item);
                    }
                });
            };

            blockInfoPromise.then(info => {
                blocksList.value = info.blocksList;
                blocksMap.value = info.blocksMap;
            });

            http.get('/api/blocks').then(response => {
                blocksConfigList.value = response;

                blocksConfigMap.value = {};
                blocksConfigList.value.forEach(c => {
                    c.blocks.forEach(b => {
                        blocksConfigMap.value[b] = c;
                    });
                });

                nextTick(() => setupObserver());
            });

            let mutationObserver = null;
            onMounted(() => {
                mutationObserver = new MutationObserver((mutations) => {
                    mutations.forEach((mutation) => {
                        if (mutation.type === 'childList') {
                            for (let node of mutation.removedNodes) {
                                if (node instanceof HTMLElement) {
                                    node.querySelectorAll('div.canvas').forEach(div => renderer.deleteCanvas(div));
                                }
                            }
                        }
                    });
                });
                mutationObserver.observe(root.value, { childList: true, subtree: true });
            });

            onUnmounted(() => {
                removeObserver();
                if (mutationObserver) {
                    mutationObserver.disconnect();
                }
                renderer.dispose();
            });

            return {
                root,

                state,
                search,
                blocksList,
                blocksMap,
                blocksConfigList,
                blocksConfigMap,
                selectedConfig,
                selectConfigBlocksSnapshot,
                blockListFiltered,
                disableBlockRendering,
                showRefs,
                refs,
                code,
                search,
                session,
                blockListDiv1,
                blockListDiv2,
                visibleItems,

                backToList,
                backToEdit,
                filterBlockList,
                openAdd,
                openEdit,
                editGroup,
                remove,
                removeByBlocks,
                rescan,
                update,
                expandGroup,
                toggleBlockRendering,
                groupEditShouldShowCheckbox,
                groupEditGetCheckboxSelected,
                groupEditSetCheckboxSelected,
                groupEditIsCheckboxDisabled,
                showApiRef,
                saveCode
            };
        }
    };

    components.add(args, 'ColorBox');
    components.add(args, 'ColorPicker');
    components.add(args, 'SwitchCheckbox');
    components.add(args, 'Description');
    components.add(args, 'ScriptEditor');

    return withCss(import.meta.url, args);
}