package cl.duoc.recetaya.reservastock.function;

import cl.duoc.recetaya.reservastock.dto.ReservaStockMensajeDTO;
import cl.duoc.recetaya.reservastock.service.ReservaStockService;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.util.function.Consumer;

@Configuration
public class ReservaStockFunction {

    private static final Logger log =
            LoggerFactory.getLogger(ReservaStockFunction.class);

    @Bean
    public Consumer<SQSEvent> procesarReserva(
            ReservaStockService reservaStockService,
            JsonMapper jsonMapper) {

        return evento -> {

            if (evento == null || evento.getRecords() == null
                    || evento.getRecords().isEmpty()) {

                throw new IllegalArgumentException(
                        "Evento SQS sin mensajes");
            }

            for (SQSEvent.SQSMessage registro : evento.getRecords()) {

                ReservaStockMensajeDTO mensaje =
                        jsonMapper.readValue(
                                registro.getBody(),
                                ReservaStockMensajeDTO.class
                        );

                log.info(
                        "Procesando reserva para receta {}",
                        mensaje.idReceta()
                );

                reservaStockService.procesar(mensaje);

                log.info(
                        "Procesamiento finalizado para receta {}",
                        mensaje.idReceta()
                );
            }
        };
    }
}