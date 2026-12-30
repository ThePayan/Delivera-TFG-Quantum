import {
    createMap, addMarker, addRoute, clusterOptions, fitBounds,addFmsRoute,
    attachRouteVisibilityHandler, currentLocationOf, isActiveOrder, hasOriginCoords,
    routesOverlays,
    initOverlays,
    addlayer,
    initLayer,
  } from '@/composables/useDeliveraMap'
  
import { MAP_DEFAULT_CENTER, MAP_DEFAULT_ZOOM_REGION } from '@/constants/map'
import L from 'leaflet'
import { computed, markRaw, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'

export function useRoutesMap() {

    const router = useRouter()
  
    const realCostBySlot = ref({})
    const markersByReference = ref({})
    const layersBySolver = ref({})
    const layersBySlot = ref({})


   
   
    const { t } = useI18n() 
   

    const colorBySolver = {
        "GREEDY":"#283593",
        "GENETIC":"#026901",
        "ANNEALING":"#460202",
        "QISKIT":"#6a1b9a",
        "DWAVE":"#00838f",
        "HGS":"#d841db"
    }

    const dashedColorBySolver = {
        "GREEDY":"#283593",
        "GENETIC":"#026901",
        "ANNEALING": "#460202",
        "QISKIT": "#6a1b9a",
        "DWAVE": "#00838f",
        "HGS":"#d841db"
    }



    // Prepara la capa de un solver en una ranura y la enseña ya en el mapa. Si se repite
    // el solver se reutiliza vacía, para no duplicarla en el selector de capas.
    function startSolution({map, layerOverlay, slotId, solverType}) {
        const previous = layersBySlot.value[slotId]?.[solverType]
        const solution = markRaw({ root: previous?.root ?? initLayer() })
        layersBySlot.value = {
            ...layersBySlot.value,
            [slotId]: { ...layersBySlot.value[slotId], [solverType]: solution }
        }
        if (previous) {
            solution.root.clearLayers()
        } else {
            solution.root.addTo(map)
            addlayer(
                layerOverlay,
                solution.root,
                `${t(`routes.layers.${solverType}`)}-${t(`routes.tables.slot`)} ${slotId}`)
        }
        return solution
    }

    function clearSolution({slotId, solverType}) {
        layersBySlot.value[slotId]?.[solverType]?.root.clearLayers()
    }

    function clearSolutions({layerOverlay}) {
        for (const solutions of Object.values(layersBySlot.value)) {
            for (const {root} of Object.values(solutions)) {
                root.remove()
                layerOverlay.removeLayer(root)
            }
        }
        layersBySlot.value = {}
        realCostBySlot.value = {}
    }


    function unmountMap(map, layersBySolver, layerOverlay) {
        if (layersBySolver.value) {
            Object.entries(layersBySolver.value).forEach(([type,data])=> {
                data.root?.remove()
                for (const route of data.routes) {
                    route.layer?.remove()
                }

            })
        }
        if (layerOverlay) {layerOverlay.remove(); layerOverlay = null}
        if (map) { map.remove(); map = null } 
    }

        

    function addMarkerToMap(map,elemets, name, titlePrefix, customColor) {
        let index = 1
        for (const elemet of elemets) {
            const marker = addMarker(map,{
                id: elemet.id,
                lat: elemet.lat,
                lon: elemet.lng,
                kind:name,
                title: `${t(`routes.${titlePrefix}`)}`+"-"+index,
                customColor: customColor? customColor :  name === "OWN_UNIT" ? '#000000' :"#6d6d6d",
                actionLabel: t('routes.viewDetail'),
                navigateTo: getNavigate(titlePrefix, elemet.id) ,router
            })
            markersByReference.value = {
                ... markersByReference.value,
                [titlePrefix+"-"+elemet.id]: marker
            }
            marker.addTo(map)
            index++
        }
    }

    function originNavigateTo(id) {
        return `/units/${id}`
      }
    function orderNavigateTo(id) {
        return `/orders/${id}`
    }

    function getNavigate(name, id) {
        if ("depot" === name) {
            return originNavigateTo(id)
        } else {
            return orderNavigateTo(id)
        }
    }
     

    
    function addCustomers({map,customers, customColor = null}) {
        addMarkerToMap(map,customers,"customers","customer", customColor)
        
    }

    function addDepots({map,depots, customColor = null}) {
        addMarkerToMap(map,depots,"OWN_UNIT","depot", customColor)
    }

    function getCoordinatesByElemetId(elemets) {
        return [...elemets].reduce((acc,elemet) => {
            acc[elemet.id] = {lat: elemet.lat, lon: elemet.lng}
            return acc
        },{})
    }

    function addRouteOrderMarker(map, route, customersById, depotsById, solverType, routeIndx, dashed) {
        const depotId = route.depotId
        const depotCoords = depotsById[depotId]
        if (depotCoords){
            addMarker(map,{
                id: solverType+'-'+depotId,
                lat: depotCoords.lat,
                lon: depotCoords.lon,
                kind: 'OWN_UNIT',
                title: `${t('routes.depot')}`,
                subtitle: `${depotId}`,
                customColor: getRouteColor(solverType),
                actionLabel:  t('routes.viewDetail'),
                navigateTo: originNavigateTo(depotId), router
            }).addTo(map)
        }
        for (let stop = 0; stop< route.stops.length ; stop++) {
            const client = route.stops[stop]
            const clientCoords = customersById[client]
            
            if (!clientCoords) continue;
            addMarker(map,{
                id: solverType+'-'+client,
                lat: clientCoords.lat,
                lon: clientCoords.lon,
                kind: 'STOP',
                title: `${t('routes.customer')}` ,
                subtitle: `${client}`,
                stop: stop+1,
                customColor: getRouteColor(solverType, dashed),
                actionLabel:  t('routes.viewDetail'),
                navigateTo: orderNavigateTo(client), router
            }).addTo(map)
        }

    }
    


    function getRouteColor(solverType, dashed) {
        if (dashed) {
            return dashedColorBySolver[solverType] ?? "#000000"
        }else {
            return colorBySolver[solverType] ?? "#000000"
        }
    }

    function accumulateRealCostBySlotAndSolver({
        slotId, 
        solverType,
        routeMetrics
    }) {
        if (!realCostBySlot.value[slotId]) {
            realCostBySlot.value = {
                ...realCostBySlot.value,
                [slotId]: {}
            }
        }
        const slotEntry = realCostBySlot.value[slotId]
        slotEntry[solverType] = routeMetrics

        realCostBySlot.value = {
            ...realCostBySlot.value,
            [slotId]: slotEntry
        }

        

    }


    // TODO: REFACTOR
    async function drawRoutes({
        routes, 
        customers, 
        depots, 
        solverType,
        slotId,
        map,
        layerOverlay
    }) {
        const solution = startSolution({map, layerOverlay, slotId, solverType})
        const customersById = getCoordinatesByElemetId(customers)
        const depotsById = getCoordinatesByElemetId(depots)
        const addRoutesPromises = []
        let routeIndx = 0
        //const osrmRoutes = []
        const routeMetrics = {
            distance: 0,
            duration: 0
        }        
        for (const route of routes) {
            const useDataFunction = (data) => {
                //osrmRoutes.push(data)
                const route = data.routes?.[0]
                if (!route) {
                    return
                }
                routeMetrics.distance += route.distance
                routeMetrics.duration += route.duration
            }

            const drawRoute = route.stops && !route.vehicleId.startsWith("V-FALLBACK") 
            const drawDashedRoute = route.vehicleId.startsWith("V-GA-")
            if (drawRoute) {
                
                const depotId = route.depotId
                const depotCoords = depotsById[depotId]
                if (!depotCoords) continue;
                // map
                const layer = initLayer()
                addRouteOrderMarker(layer, route,customersById,depotsById, solverType, routeIndx, drawDashedRoute)
                addRoutesPromises.push(
                    addFmsRoute(
                        layer,
                        {
                            depotId: depotId,
                            stops: route.stops,
                            depotsById: depotsById,
                            customersById: customersById,
                            markers: markersByReference.value,
                            color: `${getRouteColor( solverType, drawDashedRoute )}`,
                            useDataFunction: useDataFunction,
                            dashed: drawDashedRoute
                        }
                    )
                )
                layer.addTo(solution.root)

                routeIndx++
            }
        }
        
        await Promise.all(addRoutesPromises)
        // Mientras respondía OSRM han podido cambiar los datos o repetirse el solver.
        if (layersBySlot.value[slotId]?.[solverType] !== solution) return
        accumulateRealCostBySlotAndSolver({slotId, solverType, routeMetrics})
    }

    async function benchmarkAccumulateRealCostBySlotAndSolver({
        routes, 
        customers, 
        depots, 
        solverType,
        slotId
    }) {
        const customersById = getCoordinatesByElemetId(customers)
        const depotsById = getCoordinatesByElemetId(depots)
        const addRoutesPromises = []
        let routeIndx = 0
        //const osrmRoutes = []
        const routeMetrics = {
            distance: undefined,
            duration: undefined
        }        
        
        
        accumulateRealCostBySlotAndSolver({slotId, solverType, routeMetrics})
    }




    return  {
        realCostBySlot,
        markersByReference,
        layersBySolver,
        layersBySlot,
        addCustomers,
        addDepots, 
        drawRoutes,
        unmountMap,
        clearSolution,
        clearSolutions,
        benchmarkAccumulateRealCostBySlotAndSolver
    }
}