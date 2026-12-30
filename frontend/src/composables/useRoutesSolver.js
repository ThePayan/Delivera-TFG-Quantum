import { useI18n } from "vue-i18n"
import { useSelections } from "./useSelections"
import { computed, onMounted, ref, watch } from "vue"
import { useLoad } from "./useLoad"
import { useServices } from "./useServices"
import { addlayer, initSolverLayer } from "./useDeliveraMap"
import { icon } from "leaflet"
import { useParamBuilder } from "./useParamBuilder"

export function useRoutesSolver(
    {
        disabledNextPhases,
        goToPhase,
        allowNextPhase,
        getCurrentPhaseName
    },
    {
        isComparisonMode, 
        isCustomMode
    },
    {
        groupsRows,
        getSlotInstance,
        countSlots
    }
) {

    const { t } = useI18n() 
    const {
        selections,
        selectOnlyOne,
        toggleSelection
    } = useSelections()
    const {post, executeLoad} = useLoad()
    const dataApi = useServices('data-service')
    const routesBySolver = ref({})

    const routesByCluster =ref({})

    const {build} = useParamBuilder()

    const paramsErrors = ref([])
    const routesErrors = ref([])
    const showCatalog = ref(false)

    const slotRows = computed(() => setSlotRows())

    // Los resultados solo valen para las ranuras con las que se calcularon. dataVersion
    // descarta además las respuestas que llegan cuando los datos ya son otros.
    let dataVersion = 0

    function otherSolverResults(slotId, solverType) {
        return (routesByCluster.value[slotId] || []).filter(({ solver }) => solver !== solverType)
    }

    const userSolvers = ref([])

    const errorLoadingUserSolvers = ref('')

    const solverParams = ref([]) 

    watch(userSolvers, () => {
        const transformParam =  parameter => 
            {
                const tmp = {
                    ...parameter,
                    type: parameter.type === "DECIMAL" ? "NUMBER" : parameter.type,
                    minimum:  parameter.min,
                    maximum:  parameter.max,
                    // Sin valor por defecto decide el solver: poner el mínimo limitaba QISKIT a 1 s.
                    default: parameter.defaultValue ?? null,
                    value: parameter.defaultValue ?? null,
                    enabled: true
                }

                if (parameter?.values?.length > 0) {
                    tmp['enum'] = parameter.values
                }
             
                return tmp
            }

        const paramsBySolver = {}
        for (const solverInfo of userSolvers.value) {
            const params = []
            for (const param of solverInfo.parameters || []) {
                const transformedParam = transformParam(param)
                params.push(transformedParam)
            }
            const normalizedParams = build(params)
            const tmpParamsErrors = [
                ...paramsErrors.value
            ]
            normalizedParams.errors.forEach(error => {
                    tmpParamsErrors.push({
                        source: "paramsNormalization",
                        error: error
                    })
                }
            )
            paramsErrors.value = tmpParamsErrors
            paramsBySolver[solverInfo?.solver] = normalizedParams.params
        }
     
       

        solverParams.value =  Object.entries(paramsBySolver)

    })


    function updateSolverValues(solver, values) {
        const tmp = [...solverParams.value]
    
        const entry = tmp.find(([name]) => name === solver)
    
        if (!entry) {
            return
        }
    
        const [, params] = entry
    
        params.forEach(param => {
            if (values[param.name] !== undefined) {
                param.value = values[param.name]
            }
        })
    }

    

    onMounted(() => {
        executeLoad(
            dataApi, 
            "/fms/routing/available/solvers", 
            userSolvers, 
            errorLoadingUserSolvers
        )

    })

    const allSolvers = [
        {
            id:1,
            name: t("routes.solvers.GREEDY.name"),
            description: t("routes.solvers.GREEDY.description"),
            icon: "pi pi-bolt",
            type: "GREEDY"
        },{
            id:2,
            name: t("routes.solvers.GENETIC.name"),
            description: t("routes.solvers.GENETIC.description"),
            icon: "pi pi-share-alt",
            type: "GENETIC"
        }, {
            id:3,
            name: t("routes.solvers.ANNEALING.name"),
            description: t("routes.solvers.ANNEALING.description"),
            icon: "pi pi-sparkles",
            type: "ANNEALING"
        }, {
            id:4,
            name: t("routes.solvers.QISKIT.name"),
            description: t("routes.solvers.QISKIT.description"),
            icon: "pi pi-microchip",
            type: "QISKIT"
        }, {
            id:5,
            name: t("routes.solvers.DWAVE.name"),
            description: t("routes.solvers.DWAVE.description"),
            icon: "pi pi-cloud",
            type: "DWAVE"
        }, {
            id: 6,
            name: t("routes.solvers.HGS.name"),
            description: t("routes.solvers.HGS.description"),
            icon: "pi pi-slack",
            type: "HGS"
        }

    ]
    
    const solvers = computed(() => {  
        return allSolvers.filter(solver => userSolvers.value?.has?.(solver.type.toLowerCase()) )
    })

    const translateSolver = {
        "GREEDY":"GREEDY",
        "GENETIC":"GENETIC",
        "ANNEALING": "ANNEALING",
        "QISKIT": "QISKIT",
        "DWAVE": "DWAVE",
        "HGS":"HGS"
    }
    
    function getSolverNames() {
        return Object.keys(translateSolver)
    }
    
        
    
    function selectSolver(id) {
        if (isComparisonMode()) {
            toggleSelection(id,selections)
            allowNextPhase()
        } else if (isCustomMode()) {
            const oneSelected = selectOnlyOne(id,selections)
            if (oneSelected) {
                goToPhase(5)
            } else {
                disabledNextPhases()
            }
        }
    }
    
    function showSolverSelector() {
        return getCurrentPhaseName() === "selectSolvers"
    }

    function isSolved(solverType) {
        return routesBySolver.value[solverType]
    }

    function getSolverParamsValues(solver) {
        const normalizedParams = solverParams.value.find(([_name,]) => _name === solver)?.[1] || []

        return [...normalizedParams].reduce((acc, param) => {
            // Un parámetro vacío no se envía: lo rellena el FMS o lo decide el solver.
            if (param.value !== null && param.value !== undefined) {
                acc[param.name] = param.value
            }
            return acc
        },{})
    }


    async function executeSlots({data,layersBySolver , drawFunction = () => {}, urlBase = undefined}) {
        const promises = []
        const drawPromises = []
        getSolverNames().forEach(name => initSolverLayer(name, layersBySolver) )
        const {
            customers,
            depots
        } = data.value
        const startedVersion = dataVersion

        for (const slotRow of slotRows.value) {
            const solversSelected = []
            const instance = slotRow.instance
            const payload = {
                customers: Array.from(instance.customers),
                depots: Array.from(instance.depots)
            };
            
            getSolverNames().forEach(name => {
                if (slotRow[name]) {
                    const body = {...payload, parameters:getSolverParamsValues(name) }
                    console.log(body)
                    let promise = promiseExecuteSolver(slotRow.id, body, name, urlBase).then(() => {
                        if (startedVersion !== dataVersion) return
                        const slotResult = routesByCluster.value[slotRow.id]
                        if (slotResult) {
                            console.log(slotResult,name)
                            const solution = [...slotResult].find((entry) => {
                                console.log(entry?.solver, name, entry?.solver  === name)
                                return entry?.solver  === name
                            })?.solution
                            console.log(solution)
                            if (solution){
                                drawPromises.push(
                                    drawFunction({
                                        routes: solution.routes,
                                        customers: customers,
                                        depots: depots, 
                                        solverType: name, 
                                        slotId: slotRow.id
                                    })
                                )
                            }
                        }
                    })
                    promises.push(promise)
                }
            })
        }

        //await Promise.all(promises)
        //await Promise.all(drawPromises)
        // ALL PROMISES EXECUTED
    }





    async function executeSlotsV1({data,layersBySolver , drawFunction = () => {}, urlBase = undefined}) {
        const promises = []
        getSolverNames().forEach(name => initSolverLayer(name, layersBySolver) )
        
        for (const slotRow of slotRows.value) {
            const solversSelected = []
            const instance = slotRow.instance
            const payload = {
                customers: Array.from(instance.customers),
                depots: Array.from(instance.depots)
            };
            
            getSolverNames().forEach(name => {
                if (slotRow[name]) {
                    payload['parameters'] = getSolverParamsValues(name)

                    promises.push(promiseExecuteSolver(slotRow.id, payload, name, urlBase))
                }
            })
        }

        await Promise.all(promises)
        const {
            customers,
            depots
        } = data.value
        const drawPromises = []
        for (const slotRow of slotRows.value) {
            const slotResult = routesByCluster.value[slotRow.id]
            if (slotResult) {
                for (const {solver, solution} of slotResult) {
                    drawPromises.push(
                        drawFunction({
                            routes: solution.routes,
                            customers: customers,
                            depots: depots, 
                            solverType: solver, 
                            slotId: slotRow.id
                        })
                    )
                }
               
            }
        }
        await Promise.all(drawPromises)
    }
    

    
    

    // Un 422 trae el informe de validación del FMS (DI-20): sus "errors" dicen por qué
    // el solver no puede resolver el problema. Otros errores traen "message" o "code".
    function solverErrorDetail(error) {
        if (Array.isArray(error?.errors) && error.errors.length > 0) {
            return error.errors.map(issue => issue.message).join("; ")
        }
        return error?.message || error?.code || t('error.connection')
    }

    async function  promiseExecuteSolver(
        slotId, 
        instance, 
        solverType, 
        urlBase = "/fms/routing/solve/cluster" 
    ) {
        if (translateSolver[solverType] && !isSolved(solverType)) {
            const startedVersion = dataVersion
            // Si esta ejecución falla, no debe quedar a la vista el resultado anterior.
            routesByCluster.value = {
                ...routesByCluster.value,
                [slotId]: otherSolverResults(slotId, solverType)
            }
            return post(
                dataApi,
                `${urlBase}?solverType=${translateSolver[solverType]}`,
                instance,
                routesByCluster,
                routesErrors,
                null,
                (data) => {
                    if (startedVersion !== dataVersion) return routesByCluster.value
                    return {
                        ...routesByCluster.value,
                        [slotId]: [...otherSolverResults(slotId, solverType), {solver: solverType, solution: data}]
                    }
                },
                // post() guarda en routesErrors lo que devuelve esta función.
                (error) => [
                    ...(routesErrors.value || []),
                    {
                        source: "executingSolvers",
                        error: `SOLVER ${solverType} ERROR: ${solverErrorDetail(error)}`
                    }
                ]
            )
        }else {
            // TODO: HANDLE ERRORS
            routesErrors.value = [... routesErrors.value, {
                    source: `availableSolvers`,
                    error:`NO SOLVER TYPE AVAILABLE: ${solverType}`
                }  
            ]
            return () => {}
        }
        
    }


    function forExistingSelectedSolvers(executeFunction) {
        for (const id of selections.value) {
            const solver = solvers.value.find(_solver => _solver.id === id)
            if (solver.type) {
                executeFunction(solver)
            }
        }
    }
    

    async function executeAllSelected({
        data,
        layersBySolver, 
        drawFunction = () => {},
        urlBase = undefined
    }) {
        const promises = []
        forExistingSelectedSolvers((solver) => {
            initSolverLayer(solver.type, layersBySolver)
            promises.push(promiseExecuteSolver(solver.type))
        })
        await Promise.all(promises)
        const {
            customers,
            depots
        } = data.value
        const drawPromises = []
        forExistingSelectedSolvers((solver) => {
            drawPromises.push(drawFunction(routesBySolver.value[solver.type].routes, customers,depots, solver.type))
        })
        await Promise.all(drawPromises)
        /*
        Object.entries(layersBySolver.value).map(([solverType,layer]) =>{
            layer.root.addTo(map)
            addlayer(layerOverlay,layer.root,`S-${solverType}`)
        })*/
    
    }
    

    function createSlotRow(instance) {
        Object.keys(translateSolver).forEach(solverName => {
            instance[solverName] = false
        })
        instance.execute = false
        instance.executed = false
        return instance
    }

    function setSlotRows() {
        const newSlotRows = []
        const instances = []
        const totalSlots = countSlots()
        for(let i = 0; i<totalSlots ; i++) {
            const instance = getSlotInstance(i)
            // Al reagrupar, los grupos cambian un momento antes que sus ranuras.
            if (!instance) continue
            const totalCustomers = instance.customers?.size
            const totalDepots = instance.depots?.size
            if( totalCustomers == 0 && totalDepots == 0) {
                continue
            }
            instances.push({
                id: i, 
                instance: instance, 
                totalCustomers: totalCustomers, 
                totalDepots: totalDepots
            })
        }

        instances.forEach( instance => {
            newSlotRows.push(createSlotRow(instance))
        })

        return newSlotRows
    }

    function getSolverDistance({slotId, solverType}) {
        let distance = undefined
        const slotEntry = routesByCluster.value[slotId]
        if (slotEntry) {
            const solverSolution = slotEntry.find( 
                solution => solution.solver === solverType
            )
            if (solverSolution) {
                distance = solverSolution.solution.totalCost
            }
        }
        return distance

    }
    
    function toggleCatalog() {
        showCatalog.value = !showCatalog.value
    }

    function disableSelection(slotId,solverName) {
        const slot = slotRows.value.find(slot => slot.id === slotId)
        let disable = true
        if (isComparisonMode() && userSolvers.value?.has(solverName?.toLowerCase())) {
            disable = false
        } else if (isCustomMode()) {
            // TODO
            let anyActive = ""
            for (const name of getSolverNames()) {
                if (slot[name]) {
                    anyActive = name
                    break;
                }
            }
            if (!anyActive) {
                disable = false
            } else if(anyActive === solverName) {
                disable = false
            }
             
        }

        return disable || slot.totalDepots == 0

    }

    // Va al final porque watch calcula slotRows al momento y necesita todo lo de arriba.
    watch(slotRows, () => {
        dataVersion++
        routesByCluster.value = {}
    })

    return {
        selectedSolversId: selections,
        solvers,
        allSolvers,
        showCatalog,
        routesBySolver,
        routesErrors,
        paramsErrors,
        slotRows,
        routesByCluster,
        solverParams,
        selectSolver,
        showSolverSelector,
        promiseExecuteSolver,
        executeAllSelected,
        toggleCatalog,
        getSolverNames,
        disableSelection,
        executeSlots,
        getSolverDistance,
        updateSolverValues,
        getSolverParamsValues
    }
}