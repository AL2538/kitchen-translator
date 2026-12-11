package app.kitchentranslator

data class Phrase(val en: String, val es: String)
data class PhraseCategory(val title: String, val emoji: String, val phrases: List<Phrase>)

private fun p(en: String, es: String) = Phrase(en, es)

/**
 * Ready-made phrases for a long-term-care kitchen. Tap one in the app to hear it in Spanish.
 * Compiled from common restaurant/kitchen Spanish and geriatric-care Spanish phrase guides
 * (e.g. WebstaurantStore "Restaurant Spanish", Common Ground International "Essential Geriatric
 * Spanish") and adapted for a care-home kitchen. Uses the respectful "usted" form.
 */
val PHRASE_CATEGORIES = listOf(
    PhraseCategory(
        "Everyday", "👋", listOf(
            p("Good morning.", "Buenos días."),
            p("Good afternoon.", "Buenas tardes."),
            p("How are you?", "¿Cómo está?"),
            p("Please.", "Por favor."),
            p("Thank you very much.", "Muchas gracias."),
            p("Thank you for your hard work.", "Gracias por su buen trabajo."),
            p("Great job!", "¡Excelente trabajo!"),
            p("You are doing very well.", "Lo está haciendo muy bien."),
            p("Do you understand?", "¿Entiende?"),
            p("I don't understand.", "No entiendo."),
            p("Please speak more slowly.", "Por favor, hable más despacio."),
            p("Can you repeat that, please?", "¿Puede repetirlo, por favor?"),
            p("Show me, please.", "Muéstreme, por favor."),
            p("One moment, please.", "Un momento, por favor."),
            p("Come here, please.", "Venga, por favor."),
            p("I need your help.", "Necesito su ayuda."),
            p("Do you have any questions?", "¿Tiene alguna pregunta?"),
            p("Speak normally. The phone is listening and will translate.", "Hable normalmente. El teléfono está escuchando y va a traducir."),
            p("Take your time.", "Tómese su tiempo."),
        )
    ),
    PhraseCategory(
        "Kitchen tasks", "🍳", listOf(
            p("Please wash your hands.", "Por favor, lávese las manos."),
            p("Put on gloves.", "Póngase guantes."),
            p("Put on a hairnet.", "Póngase una redecilla."),
            p("Wash the dishes.", "Lave los platos."),
            p("Wash, rinse, and sanitize.", "Lave, enjuague y desinfecte."),
            p("Clean the counters.", "Limpie los mostradores."),
            p("Sweep and mop the floor.", "Barra y trapee el piso."),
            p("Take out the trash.", "Saque la basura."),
            p("Chop the onions.", "Pique las cebollas."),
            p("Peel the potatoes.", "Pele las papas."),
            p("Preheat the oven to 350 degrees.", "Precaliente el horno a trescientos cincuenta grados."),
            p("Stir the soup.", "Revuelva la sopa."),
            p("Turn off the stove.", "Apague la estufa."),
            p("Put it in the walk-in cooler.", "Póngalo en el cuarto frío."),
            p("Put it in the freezer.", "Póngalo en el congelador."),
            p("Put away the delivery.", "Guarde el pedido que llegó."),
            p("First in, first out. Use the oldest food first.", "Primero en entrar, primero en salir. Use primero la comida más vieja."),
            p("Label and date everything.", "Ponga etiqueta y fecha a todo."),
            p("Restock your station.", "Vuelva a surtir su estación."),
            p("How much is left?", "¿Cuánto queda?"),
            p("We are out of milk.", "Se nos acabó la leche."),
            p("Is it ready?", "¿Está listo?"),
            p("Set up the tray line.", "Prepare la línea de bandejas."),
            p("Lunch service starts in fifteen minutes.", "El servicio del almuerzo empieza en quince minutos."),
            p("Dinner service starts in fifteen minutes.", "El servicio de la cena empieza en quince minutos."),
            p("Hurry, please.", "Rápido, por favor."),
        )
    ),
    PhraseCategory(
        "Food safety", "🌡️", listOf(
            p("Check the temperature.", "Revise la temperatura."),
            p("Use the thermometer.", "Use el termómetro."),
            p("Write the temperature in the log.", "Anote la temperatura en el registro."),
            p("Hot food must stay at 135 degrees or higher.", "La comida caliente debe estar a ciento treinta y cinco grados o más."),
            p("Cold food must stay at 41 degrees or lower.", "La comida fría debe estar a cuarenta y un grados o menos."),
            p("Cook chicken to 165 degrees.", "Cocine el pollo a ciento sesenta y cinco grados."),
            p("Cool the food quickly in an ice bath.", "Enfríe la comida rápido en un baño de hielo."),
            p("Thaw it in the refrigerator, not on the counter.", "Descongélelo en el refrigerador, no en el mostrador."),
            p("Change your gloves.", "Cámbiese los guantes."),
            p("Don't use the same cutting board for raw meat and vegetables.", "No use la misma tabla para la carne cruda y las verduras."),
            p("Is this expired?", "¿Esto está vencido?"),
            p("Throw it away.", "Tírelo a la basura."),
            p("When in doubt, throw it out.", "Si tiene duda, tírelo."),
            p("Check the sanitizer strength.", "Revise la concentración del desinfectante."),
            p("The health inspector is here.", "El inspector de salud está aquí."),
        )
    ),
    PhraseCategory(
        "Special diets", "🥣", listOf(
            p("This resident has a special diet.", "Este residente tiene una dieta especial."),
            p("Check the diet card on the tray.", "Revise la tarjeta de dieta en la bandeja."),
            p("Pureed diet.", "Dieta en puré."),
            p("Minced and moist.", "Picado fino y húmedo."),
            p("Soft and bite-sized.", "Suave y en trocitos."),
            p("Mechanical soft diet.", "Dieta blanda mecánica."),
            p("Thickened liquids, nectar thick.", "Líquidos espesados, consistencia de néctar."),
            p("Thickened liquids, honey thick.", "Líquidos espesados, consistencia de miel."),
            p("Low-sodium diet. No added salt.", "Dieta baja en sodio. Sin sal agregada."),
            p("Diabetic diet. No sugar.", "Dieta para diabéticos. Sin azúcar."),
            p("Renal diet.", "Dieta renal."),
            p("Gluten-free.", "Sin gluten."),
            p("Lactose-free.", "Sin lactosa."),
            p("This resident is allergic to peanuts.", "Este residente es alérgico al cacahuate."),
            p("This resident is allergic to shellfish.", "Este residente es alérgico a los mariscos."),
            p("Choking risk. Cut the food into small pieces.", "Riesgo de atragantamiento. Corte la comida en pedazos pequeños."),
            p("Double-check the tray before it leaves.", "Revise la bandeja otra vez antes de que salga."),
            p("This tray goes to room twelve.", "Esta bandeja va al cuarto doce."),
            p("Make a substitute plate.", "Prepare un plato sustituto."),
            p("The resident doesn't like this. Offer something else.", "Al residente no le gusta esto. Ofrézcale otra cosa."),
            p("Snacks for the nurses' station.", "Meriendas para la estación de enfermería."),
        )
    ),
    PhraseCategory(
        "Residents", "🧓", listOf(
            p("Good morning. How are you feeling today?", "Buenos días. ¿Cómo se siente hoy?"),
            p("Are you hungry?", "¿Tiene hambre?"),
            p("Are you thirsty?", "¿Tiene sed?"),
            p("Would you like coffee or juice?", "¿Quiere café o jugo?"),
            p("Would you like some more?", "¿Quiere un poco más?"),
            p("Did you enjoy your meal?", "¿Le gustó la comida?"),
            p("Is the food too hot?", "¿La comida está demasiado caliente?"),
            p("Do you need help eating?", "¿Necesita ayuda para comer?"),
            p("Take small bites.", "Dé bocados pequeños."),
            p("Please sit up straight.", "Por favor, siéntese derecho."),
            p("Are you drinking enough water?", "¿Está tomando suficiente agua?"),
            p("Are you in pain?", "¿Tiene dolor?"),
            p("Where does it hurt?", "¿Dónde le duele?"),
            p("I'll call the nurse.", "Voy a llamar a la enfermera."),
            p("Please wait here.", "Por favor, espere aquí."),
        )
    ),
    PhraseCategory(
        "Safety", "⚠️", listOf(
            p("Careful! It's hot!", "¡Cuidado! ¡Está caliente!"),
            p("Careful, sharp knife.", "Cuidado, cuchillo afilado."),
            p("Wet floor.", "Piso mojado."),
            p("Behind you!", "¡Detrás de usted!"),
            p("Are you hurt?", "¿Se lastimó?"),
            p("Do you need first aid?", "¿Necesita primeros auxilios?"),
            p("Tell me about any injury right away.", "Avíseme de cualquier lesión de inmediato."),
            p("Call 911.", "Llame al nueve uno uno."),
            p("Fire! Leave the building.", "¡Fuego! Salga del edificio."),
            p("Where is the fire extinguisher?", "¿Dónde está el extintor?"),
            p("Lift with your legs, not your back.", "Levante con las piernas, no con la espalda."),
            p("Don't mix chemicals.", "No mezcle químicos."),
            p("Wear the cut-resistant glove.", "Use el guante anticortes."),
            p("Someone is choking!", "¡Alguien se está atragantando!"),
        )
    ),
    PhraseCategory(
        "Schedule & HR", "📅", listOf(
            p("What time do you start tomorrow?", "¿A qué hora empieza mañana?"),
            p("Can you work on Saturday?", "¿Puede trabajar el sábado?"),
            p("Can you stay late today?", "¿Puede quedarse más tarde hoy?"),
            p("Take your break now.", "Tome su descanso ahora."),
            p("Your lunch break is thirty minutes.", "Su hora de almuerzo es de treinta minutos."),
            p("Don't forget to clock in.", "No se olvide de marcar su entrada."),
            p("Don't forget to clock out.", "No se olvide de marcar su salida."),
            p("Check the schedule on the wall.", "Revise el horario en la pared."),
            p("If you are sick, call me before your shift.", "Si está enfermo, llámeme antes de su turno."),
            p("Don't come to work if you have vomiting, diarrhea, or a fever.", "No venga a trabajar si tiene vómito, diarrea o fiebre."),
            p("You are off on Sunday.", "Usted descansa el domingo."),
            p("Do you want to switch shifts?", "¿Quiere cambiar de turno?"),
            p("We have a meeting at two o'clock.", "Tenemos una junta a las dos."),
            p("Payday is Friday.", "El día de pago es el viernes."),
            p("Please be on time.", "Por favor, llegue a tiempo."),
        )
    ),
)
