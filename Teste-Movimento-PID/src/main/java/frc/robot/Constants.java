/*----------------------------------------------------------------------------*/
/* Copyright (c) 2018-2019 FIRST. All Rights Reserved.                        */
/* Open Source Software - may be modified and shared by FRC teams. The code   */
/* must be accompanied by the FIRST BSD license file in the root directory of */
/* the project.                                                               */
/*----------------------------------------------------------------------------*/

package frc.robot;

/**
 * The Constants class provides a convenient place for teams to hold robot-wide numerical or boolean
 * constants.  This class should not be used for any other purpose.  All constants should be
 * declared globally (i.e. public static).  Do not put anything functional in this class.
 *
 * <p>It is advised to statically import this class (or one of its inner classes) wherever the
 * constants are needed, to reduce verbosity.
 */
public final class Constants 
{
    public static final int kTitanCanId = 42;
    
    public static final class DriveConstants 
    {
        // Configuração dos motores no controlador TitanQuad (Studica)
        public static final int kMotor1Channel = 2; // Traseira
        public static final int kMotor2Channel = 1; // Frontal Direita
        public static final int kMotor3Channel = 0; // Frontal Esquerda

        // Canais dos encoders no TitanQuad (mesmo indice do motor)
        public static final int kEncoder1Channel = kMotor1Channel;
        public static final int kEncoder2Channel = kMotor2Channel;
        public static final int kEncoder3Channel = kMotor3Channel;

        // CONFERIR NO HARDWARE: pulsos por volta da roda (Maverick + caixa de reducao)
        public static final double kEncoderTicksPerRevolution = 1464.0;
        // CONFERIR NO HARDWARE: diametro da roda omni, em metros
        public static final double kWheelDiameterMeters = 0.100;
        // Metros percorridos por pulso do encoder
        public static final double kEncoderDistancePerTick =
                (Math.PI * kWheelDiameterMeters) / kEncoderTicksPerRevolution;

        // CONFERIR NO HARDWARE: distancia do centro do robo ao centro de cada
        // roda, em metros. So entra na odometria, para converter o arco de
        // rotacao medido pelas rodas em radianos.
        public static final double kRobotRadiusMeters = 0.210;

        // Sinal da IMU: false = getAngle() ja e anti-horario positivo, que e a
        // convencao da WPILib. Valor confirmado no robo - e o que faz o
        // field-oriented apontar certo. Esta flag vale para a odometria E para
        // o driveFieldOriented ao mesmo tempo, entao os dois nunca divergem.
        public static final boolean kGyroReversed = true;

        // Limite nominal do motor DC Maverick com caixa de redução (RPM)
        public static final double kMaxRPM = 100.0;

        // Ganhos do PID de Velocidade das rodas
        public static final double kP = 0.08;
        public static final double kI = 0.000;
        public static final double kD = 0.000;

        // Limites do SlewRateLimiter (Variação máxima de potência por segundo)
        public static final double kSlewRateX = 2.0;
        public static final double kSlewRateY = 2.0;
        public static final double kSlewRateZ = 3.0;
        
        // Constantes de ganho do feedForward
        public static final double kS = 0.02; 
        public static final double kV = 0.10; 
    }

    public static final class OMSConstants 
    {
        public static final int kMotor4Channel = 3;

        public static final int kEncoder4Channel = kMotor4Channel;
        // CONFERIR NO HARDWARE: pulsos por volta da roda (Maverick + caixa de reducao)
        public static final double kEncoderTicksPerRevolution = 1464.0;
        // CONFERIR NO HARDWARE: diametro da roda omni, em metros
        public static final double kWheelDiameterMeters = 0.100;
        // Metros percorridos por pulso do encoder
        public static final double kEncoderDistancePerTick =
                (Math.PI * kWheelDiameterMeters) / kEncoderTicksPerRevolution;
        // Conversão do encoder para altura real (metros ou centímetros)
        // Ex: (Perímetro da polia ou passo do fuso) / pulsos por volta
        // Relação 26T -> 13T (2:1) com pinhão Studica (24mm primitivo) e encoder 1464 PPR
        public static final double kMetersPerTick = (2.0 * Math.PI * 0.024) / 1464.0; // ~0.000103

        //Servos
        //Pescoço
        public static final int KneckServoChannel = 12;
        // Posições do pescoço em graus (0 a 180) ou fração (0.0 a 1.0)
        // CALIBRE COM O SERVO SOLTO ANTES DE PRENDER NO MECANISMO!
        public static final double kNeckRetractedAngle = 10.0;  // Recolhido ex
        public static final double kNeckExtendedAngle  = 160.0; // Estendido ex

        //Garra
        public static final int KGrapperChannel = 13;

        public static final double kMinHeightMeters = 0.0;
        public static final double kMaxHeightMeters = 0.60;

         // Ganhos de controle (kG é fundamental para vencer a gravidade!)
        public static final double kP = 5.0;
        public static final double kI = 0.0;
        public static final double kD = 0.0;
        public static final double kG = 0.5; // Voltagem constante para segurar o peso do elevador parado

        //chaves fim de curso
        public static final int topLimitSwitch = 0;
        public static final int bottomLimitSwitch = 1;

         // Limites do TrapezoidProfile para o elevador
        public static final double kMaxVelocityMetersPerSec = 0.25;     // 25 cm/s
        public static final double kMaxAccelerationMetersPerSecSq = 0.50; // 50 cm/s²
        public static final double kHeightToleranceMeters = 0.01;       // 1 cm de tolerância

        // Alturas pré-definidas (ajuste conforme a necessidade da sua arena)
        public static final double kHeightCollect = 0.02;  // 2 cm (coleta)
        public static final double kHeightMid     = 0.25;  // 25 cm (nível intermediário)
        public static final double kHeightHigh    = 0.45;  // 45 cm (nível alto)
    }

    public static final class AutoConstants 
    {
        // Lado do quadrado, em metros
        public static final double kSquareSideMeters = 0.50;

        // Velocidade de cruzeiro (fracao de kMaxRPM)
        public static final double kDriveSpeed = 0.8;
        // Piso de velocidade: abaixo disso o robo nao vence o atrito
        public static final double kMinDriveSpeed = 0.3;
        // Distancia final em que o robo comeca a desacelerar (metros)
        public static final double kRampDownDistance = 0.2;
        // Quanto antes do alvo o lado e dado por concluido (metros)
        public static final double kDistanceTolerance = 0.005;

        // Correcao proporcional de rumo durante a translacao (saida por grau de erro).
        // TESTE COM 0.0 NA PRIMEIRA VEZ: se o robo girar em vez de corrigir,
        // o sinal esta invertido - use -0.010.
        public static final double kHeadingP = -0.010;
        // Teto da correcao de rumo, para nao virar uma rotacao
        public static final double kMaxTurnOutput = 0.10;

        // Rede de seguranca: cada lado desiste depois disso (segundos)
        public static final double kLegTimeoutSeconds = 6.0;
        // Pausa entre os lados, para o robo assentar antes de trocar de direcao
        public static final double kPauseSeconds = 2.0;

        // --- Navegacao por coordenadas de campo (DriveToPointCommand) ---
        // Saida de velocidade por metro de erro. Com 0.8 o robo sai na
        // velocidade de cruzeiro enquanto falta mais de ~0.45 m e desacelera
        // sozinho no fim, sem precisar da rampa manual do DriveDistanceCommand.
        public static final double kTranslationP = 0.8;
        // Raio em volta do ponto em que ele e considerado alcancado (metros).
        // Nao aperte abaixo da precisao real da odometria, senao o comando fica
        // oscilando em volta do alvo ate o timeout.
        public static final double kPositionTolerance = 0.020;
        // Parada em cada ponto do trajeto (segundos)
        public static final double kWaypointPauseSeconds = 3.0;
        // Rede de seguranca por ponto: cada perna desiste depois disso (segundos)
        public static final double kWaypointTimeoutSeconds = 600.0;
    }

    /**
     * Arena com os pontos A-D. As coordenadas (metros) estao no MESMO referencial da
     * odometria e do DriveToPointCommand: sao os mesmos eixos de pose.getTranslation().
     */
    public static final class ArenaConstants 
    {
        // Pose do centro do robo no inicio (coordenadas em metros no referencial da arena)
        public static final double kStartX = 0.320;
        public static final double kStartY = 1.350;
        public static final double kStartHeadingDegrees = 0.0;

        // Pontos de destino. VALORES HIPOTETICOS: troque pelos pontos reais da arena.
        // Mantenha cada ponto mais longe das paredes que LidarConstants.kSafeDistanceMeters.
        public static final double kPointAX = 0.985;
        public static final double kPointAY = 0.410;
        public static final double kPointBX = 0.985;
        public static final double kPointBY = 1.535;
        public static final double kPointCX = 2.487;
        public static final double kPointCY = 1.535;
        public static final double kPointDX = 2.906;
        public static final double kPointDY = 0.310;
    }

    public static final class LidarConstants 
    {
        // CONFERIR NO ROBO: unidade que getDistanceAt() devolve.
        // 0.001 se vier em milimetros, 1.0 se vier em metros. Veja a telemetria
        // "Lidar/Dist ... (m)": com uma parede a 0,5 m ela deve marcar ~0.5.
        public static final double kDistanceToMeters = 1.0  ;

        // CONFERIR NO ROBO: angulos do LiDAR (graus, a partir do zero do sensor) que
        // apontam para +x e para +y da odometria (os eixos de driveRobotOriented).
        // Convencao confirmada pelo usuario: 0 graus = frente (+X); 270 graus = esquerda (+Y).
        // Portanto, mantenha +X em 0 graus e +Y em 270 graus.
        // Para saber qual e o seu caso, mande o robo andar para +x e veja para onde ele vai.
        public static final double kAnglePlusXDegrees = 0.0;
        public static final double kAnglePlusYDegrees = 270.0;
        // true se o angulo do LiDAR cresce de +x para +y (calculado, nao mexa)
        public static final boolean kYFollowsX =
                ((kAnglePlusYDegrees - kAnglePlusXDegrees + 360.0) % 360.0) == 90.0;

        // Varredura usada no desvio: um raio a cada kRayStepDegrees, com tolerancia
        public static final int kRayStepDegrees = 5;
        public static final int kRayToleranceDegrees = 3;
        // Leituras menores que isso (metros) sao ignoradas: invalidas ou corpo do robo
        public static final double kMinValidMeters = 0.10;

        // Parametros para construir o mapa de ocupacao com o LiDAR.
        public static final int kMapRayStepDegrees = 1;
        public static final int kMapRayToleranceDegrees = 1;
        public static final double kMapMaxRangeMeters = 5.0;

        // Distancia do LiDAR (metros) a partir da qual o robo comeca a se afastar.
        // Lembre que o LiDAR mede do centro do robo: some o raio do chassi.
        public static final double kSafeDistanceMeters = 0.37;
        // Forca da repulsao (1.0 = no encosto ela iguala a velocidade de cruzeiro; 0.0 desliga o desvio)
        public static final double kAvoidGain = 1.0;
        // Forca do empurrao lateral quando o obstaculo esta de frente
        public static final double kSidestepGain = 1.0;
        // Lateral abaixo disso e considerada "obstaculo centrado"
        public static final double kSideDeadband = 0.05;
        // Lado do desvio quando o obstaculo esta centrado: +1 ou -1
        public static final double kDefaultDodgeSide = 0.50;
        // Dentro dessa distancia (metros) do alvo o desvio e reduzido ate zero
        public static final double kAvoidFadeDistanceMeters = 0.20;
        
        // Distância em que começa a decisão do lado do desvio
        public static final double kDecisionDistanceMeters = 0.20;

        // Distância para considerar que o obstáculo já foi ultrapassado.
        // Deve ser maior que kDecisionDistanceMeters.
        public static final double kObstacleReleaseDistanceMeters = 0.35;

        // Distância mínima observada nos setores laterais
        // para considerar que existe espaço para passar.
        public static final double kMinimumSideClearanceMeters = 0.28;

        // Setores de leitura do LiDAR
        public static final int kFrontSectorHalfAngleDegrees = 15;
        public static final int kSideSectorCenterOffsetDegrees = 45;
        public static final int kSideSectorHalfAngleDegrees = 25;

        // Resolução da amostragem dos setores
        public static final int kSectorSampleStepDegrees = 10;
        public static final int kMinimumValidSectorSamples = 2;

        // Velocidade lateral durante o desvio.
        // É uma fração da velocidade máxima usada pelo drive.
        public static final double kSidestepSpeed = 0.50;

        // Deslocamento lateral mínimo antes de liberar o desvio
        public static final double kMinSidestepMeters = 0.35;

        // Limite máximo de deslocamento lateral da manobra
        public static final double kMaxSidestepMeters = 2.0;

        // Distância mínima para considerar que a lateral passou pelo obstáculo
        public static final double kSideReleaseDistanceMeters = 0.20;

        // Quantidade de ciclos consecutivos com caminho livre
        // antes de encerrar o desvio.
        public static final int kClearCycles = 7;

        // Alinhamento com parede
        public static final int kWallAngleOffsetDegrees = 15;
        public static final int kWallSectorHalfWidthDegrees = 5;
            
        public static final double kWallMinDistanceMeters = 0.05;
        public static final double kWallMaxDistanceMeters = 3.50;
            
        // Controle de giro
        public static final double kWallAlignKp = 0.60;
        public static final double kWallAlignMaxTurn = 0.12;
        public static final double kWallAlignMinTurn = 0.025;
        public static final double kWallAlignToleranceDegrees = 0.5;
            
        // Estabilidade
        public static final int kWallAlignStableCycles = 8;
        public static final double kWallAlignTimeoutSeconds = 6.0;
            
        // Sentido da correção: inverter para -1.0 se o teste indicar
        // que o robô gira no sentido contrário ao necessário.
        public static final double kWallAlignTurnSign = -1.0;
                
    }

    public static final class OIConstants 
    {
        public static final int kJoystickPort = 0;
        public static final double kDeadband = 0.05; // 5% de zona morta
        public static final int kResetGyroButton = 1; // Botão Trigger para reset do campo
    }

        public static final class PanelConstants {

            // ENTRADAS - exemplo de endereçamento lógico
            public static final int kEmergencyStopDio = 10;
            public static final int kStopButtonDio = 9;
            public static final int kResetButtonDio = 18;
            public static final int kStartButtonDio = 11;
        
            // SAÍDAS - exemplo de endereçamento lógico
            public static final int kResetLedDio = 14;
            public static final int kStopLedDio = 19;
            public static final int kStartLedDio = 14;
            public static final int kGreenLedDio = 16;
            public static final int kRedLedDio = 15;
        }
}