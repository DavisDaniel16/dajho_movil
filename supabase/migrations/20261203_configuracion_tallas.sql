-- Migración para persistencia remota y sincronización de tallas personalizadas por negocio
CREATE TABLE IF NOT EXISTS public.configuracion_talla (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    negocio_id bigint NOT NULL REFERENCES public.negocio(id) ON DELETE CASCADE,
    tipo text NOT NULL CHECK (tipo IN ('ropa', 'calzado')),
    nombre text NOT NULL,
    nombre_normalizado text NOT NULL,
    activo boolean NOT NULL DEFAULT true,
    orden integer NOT NULL DEFAULT 0,
    version integer NOT NULL DEFAULT 1,
    creado timestamptz NOT NULL DEFAULT now(),
    actualizado timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT configuracion_talla_unica UNIQUE (negocio_id, tipo, nombre_normalizado)
);

CREATE INDEX IF NOT EXISTS idx_configuracion_talla_negocio ON public.configuracion_talla(negocio_id, tipo);

ALTER TABLE public.configuracion_talla ENABLE ROW LEVEL SECURITY;

-- RLS: Lectura habilitada a miembros autenticados del negocio activo
CREATE POLICY configuracion_talla_lectura ON public.configuracion_talla
    FOR SELECT TO authenticated
    USING (public.mi_rol(negocio_id) IS NOT NULL AND coalesce(public.negocio_activo(negocio_id), false) IS TRUE);

-- Revocación estricta de escrituras directas a la tabla
REVOKE ALL ON public.configuracion_talla FROM PUBLIC, anon;
GRANT SELECT ON public.configuracion_talla TO authenticated;
REVOKE INSERT, UPDATE, DELETE ON public.configuracion_talla FROM PUBLIC, anon, authenticated;

-- RPC Guardar Talla Config con Idempotencia por Payload, Advisory Locks y Concurrencia Optimista Exacta
CREATE OR REPLACE FUNCTION public.guardar_talla_config(
    p_negocio bigint,
    p_solicitud uuid,
    p_tipo text,
    p_nombre text,
    p_activo boolean,
    p_orden integer DEFAULT 0,
    p_version integer DEFAULT 0
)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE
    v_norm text;
    v_payload jsonb;
    v_rec public.configuracion_talla%rowtype;
    v_op public.solicitud_operacion%rowtype;
    v_res jsonb;
BEGIN
    PERFORM pg_catalog.pg_advisory_xact_lock(p_negocio);
    IF auth.uid() IS NULL OR public.mi_rol(p_negocio) IS DISTINCT FROM 'propietario' OR coalesce(public.negocio_activo(p_negocio), false) IS NOT TRUE THEN
        RAISE EXCEPTION 'Propietario y negocio activos requeridos';
    END IF;

    IF p_solicitud IS NULL OR p_tipo IS NULL OR p_activo IS NULL OR p_version IS NULL OR p_tipo NOT IN ('ropa', 'calzado') OR nullif(trim(p_nombre), '') IS NULL OR p_version < 0 THEN
        RAISE EXCEPTION 'Datos de talla inválidos';
    END IF;

    v_norm := lower(trim(p_nombre));
    IF v_norm IN ('unica', 'única') THEN
        v_norm := 'única';
        p_nombre := 'Única';
    ELSIF v_norm = 'sin talla' THEN
        p_nombre := 'Sin talla';
    ELSE
        p_nombre := trim(p_nombre);
    END IF;

    IF p_tipo = 'calzado' AND v_norm IN ('única', 'sin talla') THEN
        RAISE EXCEPTION 'Única y Sin talla no están permitidas en el catálogo de calzado';
    END IF;

    v_payload := jsonb_build_object(
        'p_tipo', p_tipo,
        'p_nombre', p_nombre,
        'p_activo', p_activo,
        'p_orden', coalesce(p_orden, 0),
        'p_version', coalesce(p_version, 0)
    );

    -- Verificación de Idempotencia por UUID de solicitud y Payload Original
    SELECT * INTO v_op FROM public.solicitud_operacion WHERE solicitud = p_solicitud;
    IF FOUND THEN
        IF v_op.negocio_id IS DISTINCT FROM p_negocio OR v_op.usuario_id IS DISTINCT FROM auth.uid() OR v_op.tipo IS DISTINCT FROM 'guardar_talla_config' OR (v_op.datos->'solicitud') IS DISTINCT FROM v_payload THEN
            RAISE EXCEPTION 'La solicitud corresponde a otra operación o contenido diferente';
        END IF;

        IF (v_op.datos->'respuesta') IS NULL THEN
            RAISE EXCEPTION 'Respuesta histórica inválida';
        END IF;

        -- Retornar la respuesta guardada en solicitud_operacion sin volver a incrementar versión
        RETURN (v_op.datos->'respuesta');
    END IF;

    -- Búsqueda de registro existente
    SELECT * INTO v_rec FROM public.configuracion_talla
    WHERE negocio_id = p_negocio AND tipo = p_tipo AND nombre_normalizado = v_norm FOR UPDATE;

    IF FOUND THEN
        -- Control de Concurrencia Optimista Exacta para Actualizaciones
        IF p_version <> v_rec.version THEN
            RETURN jsonb_build_object(
                'conflicto', true,
                'mensaje', 'VERSION_CONFLICT: La versión esperada (' || p_version || ') no coincide con la versión en servidor (' || v_rec.version || ')',
                'version_servidor', v_rec.version,
                'item', to_jsonb(v_rec)
            );
        END IF;

        UPDATE public.configuracion_talla
        SET nombre = p_nombre,
            activo = p_activo,
            orden = coalesce(p_orden, orden),
            version = v_rec.version + 1,
            actualizado = now()
        WHERE id = v_rec.id
        RETURNING * INTO v_rec;
    ELSE
        -- Creación de una talla nueva: p_version debe ser 0
        IF p_version <> 0 THEN
            RETURN jsonb_build_object(
                'conflicto', true,
                'mensaje', 'VERSION_CONFLICT: Intento de actualización sobre talla inexistente con versión ' || p_version,
                'version_servidor', 0
            );
        END IF;

        INSERT INTO public.configuracion_talla(negocio_id, tipo, nombre, nombre_normalizado, activo, orden, version)
        VALUES(p_negocio, p_tipo, p_nombre, v_norm, p_activo, coalesce(p_orden, 0), 1)
        RETURNING * INTO v_rec;
    END IF;

    v_res := jsonb_build_object(
        'conflicto', false,
        'id', v_rec.id,
        'negocio_id', v_rec.negocio_id,
        'tipo', v_rec.tipo,
        'nombre', v_rec.nombre,
        'activo', v_rec.activo,
        'orden', v_rec.orden,
        'version', v_rec.version
    );

    -- Registrar la solicitud e idempotencia atómicamente
    INSERT INTO public.solicitud_operacion(solicitud, negocio_id, usuario_id, tipo, datos, resultado)
    VALUES(p_solicitud, p_negocio, auth.uid(), 'guardar_talla_config', jsonb_build_object('solicitud', v_payload, 'respuesta', v_res), 0);

    RETURN v_res;
END;
$$;

REVOKE ALL ON FUNCTION public.guardar_talla_config(bigint, uuid, text, text, boolean, integer, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.guardar_talla_config(bigint, uuid, text, text, boolean, integer, integer) TO authenticated;

-- RPC Obtener Tallas Config
CREATE OR REPLACE FUNCTION public.obtener_tallas_config(p_negocio bigint)
RETURNS jsonb LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path='' AS $$
DECLARE
    v_res jsonb;
BEGIN
    IF auth.uid() IS NULL OR public.mi_rol(p_negocio) IS NULL OR coalesce(public.negocio_activo(p_negocio), false) IS NOT TRUE THEN
        RAISE EXCEPTION 'Membresía activa requerida';
    END IF;

    SELECT coalesce(jsonb_agg(to_jsonb(t) ORDER BY t.tipo, t.orden, t.nombre), '[]'::jsonb) INTO v_res
    FROM public.configuracion_talla t
    WHERE t.negocio_id = p_negocio;

    RETURN v_res;
END;
$$;

REVOKE ALL ON FUNCTION public.obtener_tallas_config(bigint) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.obtener_tallas_config(bigint) TO authenticated;
