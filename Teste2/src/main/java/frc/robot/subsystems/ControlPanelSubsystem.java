
package frc.robot.subsystems;

import edu.wpi.first.wpilibj.DigitalInput;
import edu.wpi.first.wpilibj.DigitalOutput;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.ParallelCommandGroup;
import edu.wpi.first.wpilibj2.command.RunCommand;
import edu.wpi.first.wpilibj2.command.SequentialCommandGroup;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
//import edu.wpi.first.wpilibj2.command.WaitCommand;
import frc.robot.Constants.PanelConstants;

public class ControlPanelSubsystem extends SubsystemBase {

    ///public enum Mode {
    //    NONE,
    //    AUTONOMOUS,
    //    TELEOP
    //}

    //public enum Request {
    //    NONE,
   //     ENABLE,
   //     DISABLE
   // }

    // Entradas


    private final DigitalInput emergencyStop ;

    private final DigitalInput startButton ;

    private final DigitalInput stopButton ;


   

    // Modo selecionado
    //private Mode selectedMode = Mode.NONE;

    // Estados anteriores para detectar o momento do pressionamento
    private boolean lastAuto = false;
    private boolean lastTeleop = false;
    private boolean lastStart = false;

    public ControlPanelSubsystem() {

        emergencyStop = new DigitalInput(PanelConstants.kEmergencyStopDio);
        startButton = new DigitalInput(PanelConstants.kStartButtonDio);
        stopButton = new DigitalInput(PanelConstants.kStopButtonDio);

        
        // Inicializa como desabilitado
        
    }

    
    public boolean getEStop(){
        return emergencyStop.get();
    }

    public boolean getStartButton(){
        return startButton.get();
    }
    public boolean getStopButton(){
        return stopButton.get();
    }

   
  

    @Override
   public void periodic() {

    SmartDashboard.putBoolean(
        "Panel/EStop raw",
        emergencyStop.get()
    );

    SmartDashboard.putBoolean(
        "Panel/START raw",
        startButton.get()
    );

    
    }

   

    
}

    /**
     * Faz a leitura do painel e retorna uma solicitação
     * de habilitação ou desabilitação.
     *
     * Deve ser chamado pelo Robot.robotPeriodic().
     */
    /*public Request poll(boolean robotEnabled) {

        // Chave geral NA: ligada = entrada LOW

        // Emergência NF: pressionada ou fio rompido = entrada HIGH
        boolean emergencyActive = emergencyStop.get();

        // Botões NA: pressionado = entrada LOW
        boolean autoPressed = !autoButton.get();
        boolean teleopPressed = !teleopButton.get();
        boolean startPressed = !startButton.get();

        // Detecta bordas de subida dos botões lógicos
        boolean autoEdge = autoPressed && !lastAuto;
        boolean teleopEdge = teleopPressed && !lastTeleop;
        boolean startEdge = startPressed && !lastStart;

        boolean safetyOK = masterOn && !emergencyActive;

        Request request = Request.NONE;

        // Se a chave geral desligar ou a emergência for acionada,
        // remove a seleção e solicita desabilitação.
        if (!safetyOK) {

            selectedMode = Mode.NONE;

            if (robotEnabled) {
                request = Request.DISABLE;
            }

        } else if (!robotEnabled) {

            // Seleção de modo permitida somente desabilitado
            if (autoEdge && teleopEdge) {

                selectedMode = Mode.NONE;

            } else if (autoEdge) {

                selectedMode = Mode.AUTONOMOUS;

            } else if (teleopEdge) {

                selectedMode = Mode.TELEOP;
            }

            // START só funciona com modo selecionado
            if (startEdge && selectedMode != Mode.NONE) {
                request = Request.ENABLE;
            }
        }

        // Guarda os estados para a próxima leitura
        lastAuto = autoPressed;
        lastTeleop = teleopPressed;
        lastStart = startPressed;

        // Atualiza os LEDs
        updateLeds(robotEnabled, safetyOK);

        // Informações para o SmartDashboard
        SmartDashboard.putString(
            "Panel/Mode",
            selectedMode.toString()
        );

        SmartDashboard.putBoolean(
            "Panel/Master Switch",
            masterOn
        );

        SmartDashboard.putBoolean(
            "Panel/Emergency",
            emergencyActive
        );

        SmartDashboard.putBoolean(
            "Panel/Safety OK",
            safetyOK
        );

        SmartDashboard.putBoolean(
            "Panel/Robot Enabled",
            robotEnabled
        );

        return request;
    }

    private void updateLeds(
            boolean robotEnabled,
            boolean safetyOK) {

        autoLed.set(selectedMode == Mode.AUTONOMOUS);

        teleopLed.set(selectedMode == Mode.TELEOP);

        // LED START aceso quando o painel está pronto para iniciar
        startLed.set(
            safetyOK &&
            selectedMode != Mode.NONE &&
            !robotEnabled
        );

        greenLed.set(robotEnabled);
        redLed.set(!robotEnabled);
    }

    public Mode getSelectedMode() {
        return selectedMode;
    }

    public void selectAutoIfNone() {
        if (selectedMode == Mode.NONE) {
            selectedMode = Mode.AUTONOMOUS;
        }
    }

    public void selectTeleopMode() {
        selectedMode = Mode.TELEOP;
    }

    public void setRobotEnabled(boolean enabled) {
        greenLed.set(enabled);
        redLed.set(!enabled);
    }
}
*/